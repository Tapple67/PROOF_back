package com.proof.experience;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.document.service.DocumentService;
import com.proof.experience.dto.ExperienceResponse;
import com.proof.experience.entity.NodeType;
import com.proof.experience.repository.ExperienceSpaceRepository;
import com.proof.experience.service.ExperienceSpaceService;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.support.IntegrationTestSupport;

import jakarta.persistence.EntityManager;

/** 경험 공간 저장 (Python 응답은 가짜로 만든다) */
class ExperienceSpaceServiceTest extends IntegrationTestSupport {

    @Autowired
    private ExperienceSpaceRepository experiences;

    @Autowired
    private DocumentRepository documents;

    @Autowired
    private DocumentVersionRepository versions;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private MockMvc mvc;

    private long userId;
    private long documentId;

    @BeforeEach
    void insertDocument() {
        userId = insertUser("space@example.com", "경험", "PERSONAL", null, null);
        insertResume();
    }

    @Test
    void 자료를_분류_항목_세부_내용으로_저장한다() {
        List<ExperienceResponse> saved = importWith(item("Q-Flow", "SKILLS", "Java, JPA"));

        assertThat(saved).extracting(ExperienceResponse::nodeType)
                .containsExactlyInAnyOrder(NodeType.CATEGORY, NodeType.ITEM, NodeType.FIELD);
        ExperienceResponse field = find(saved, "사용 스킬");
        assertThat(field.content()).isEqualTo("Java, JPA");
        assertThat(field.parentId()).isEqualTo(find(saved, "Q-Flow").experienceId());
        assertThat(field.sourceLocation()).isEqualTo("v1.pdf");
        assertThat(field.isEdited()).isFalse();
    }

    @Test
    void 다시_가져오면_최신_버전으로_그_자료의_항목만_바꾼다() {
        importWith(item("예전 항목", "ROLE", "백엔드"), item("그대로인 항목", "ROLE", "백엔드"));
        long firstDocumentId = documentId;
        insertResume();
        importWith(item("다른 자료 항목", "ROLE", "백엔드"));

        documentId = firstDocumentId;
        insertVersion(2, "DONE");
        insertVersion(3, "PENDING");
        List<ExperienceResponse> saved = importWith(
                item("그대로인 항목", "ROLE", "백엔드"), item("새 항목", "ROLE", "프론트엔드"));

        assertThat(saved).filteredOn(node -> node.nodeType() == NodeType.ITEM)
                .extracting(ExperienceResponse::title)
                .containsExactlyInAnyOrder("다른 자료 항목", "그대로인 항목", "새 항목");
        assertThat(saved).filteredOn(node -> node.nodeType() == NodeType.CATEGORY).hasSize(1);
        assertThat(find(saved, "새 항목").sourceLocation()).isEqualTo("v2.pdf");
    }

    @Test
    void 정리에_실패하거나_경험이_없으면_저장된_내용을_바꾸지_않는다() {
        importWith(item("Q-Flow", "ROLE", "백엔드"));

        assertError(() -> service(withServerError()).importDocument(userId, documentId), ErrorCode.INTERNAL_ERROR);
        assertError(() -> service(json("")).importDocument(userId, documentId), ErrorCode.CONFLICT);
        assertThat(service(null).list(userId)).hasSize(3);
    }

    @Test
    void 남의_자료는_가져올_수_없고_남의_경험은_보이지_않는다() {
        List<ExperienceResponse> saved = importWith(item("Q-Flow", "ROLE", "백엔드"));

        assertError(() -> service(null).importDocument(PERSONAL_ID, documentId), ErrorCode.NOT_FOUND);
        assertThat(service(null).list(PERSONAL_ID)).extracting(ExperienceResponse::experienceId)
                .doesNotContain(find(saved, "Q-Flow").experienceId());
    }

    @Test
    void 자료를_지우면_그_자료의_경험도_지워진다() {
        importWith(item("Q-Flow", "ROLE", "백엔드"));

        // 실제 삭제 요청처럼 앞에서 읽은 엔티티가 남아 있지 않게 한다.
        entityManager.flush();
        entityManager.clear();
        documentService.delete(userId, documentId);

        assertThat(count()).isEqualTo(1);
    }

    @Test
    void 개인_회원만_조회할_수_있다() throws Exception {
        mvc.perform(get("/api/v1/experiences").header("Authorization", personalToken())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/experiences").header("Authorization", companyToken())).andExpect(status().isForbidden());
    }

    private List<ExperienceResponse> importWith(String... items) {
        return service(json(String.join(",", items))).importDocument(userId, documentId);
    }

    private static String item(String title, String fieldType, String content) {
        return """
                {"title": "%s", "summary": "요약", "fields": [{"type": "%s", "content": "%s"}]}
                """.formatted(title, fieldType, content);
    }

    private static ResponseCreator json(String items) {
        return withSuccess("{\"items\": [" + items + "]}", MediaType.APPLICATION_JSON);
    }

    // 응답을 주지 않으면 Python을 부르지 않는 동작에만 쓴다.
    private ExperienceSpaceService service(ResponseCreator response) {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://python");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        if (response != null) {
            server.expect(requestTo("http://python/experience/extract"))
                    .andExpect(content().json("{\"version_id\": " + latestDoneVersion() + "}"))
                    .andRespond(response);
        }
        return new ExperienceSpaceService(experiences, documents, versions, transactionManager, builder.build());
    }

    private void insertResume() {
        jdbc.update("INSERT INTO documents (user_id, title, doc_type) VALUES (?, '이력서', 'RESUME')", userId);
        documentId = lastId();
        insertVersion(1, "DONE");
    }

    private void insertVersion(int versionNo, String parseStatus) {
        jdbc.update("""
                INSERT INTO document_versions (document_id, version_no, file_name, parse_status)
                VALUES (?, ?, ?, ?)
                """, documentId, versionNo, "v" + versionNo + ".pdf", parseStatus);
    }

    private long latestDoneVersion() {
        return jdbc.queryForObject(
                "SELECT MAX(id) FROM document_versions WHERE document_id = ? AND parse_status = 'DONE'",
                Long.class, documentId);
    }

    private long count() {
        experiences.flush();
        return jdbc.queryForObject("SELECT COUNT(*) FROM experience_spaces WHERE user_id = ?", Long.class, userId);
    }

    private static ExperienceResponse find(List<ExperienceResponse> nodes, String title) {
        return nodes.stream().filter(node -> node.title().equals(title)).findFirst().orElseThrow();
    }

    private static void assertError(ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ProofException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
