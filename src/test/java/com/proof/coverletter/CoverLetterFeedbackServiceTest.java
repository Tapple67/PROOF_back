package com.proof.coverletter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.proof.coverletter.dto.FeedbackResult.Edit;
import com.proof.coverletter.dto.FeedbackResult.Guide;
import com.proof.coverletter.repository.CoverLetterFeedbackRepository;
import com.proof.coverletter.service.CoverLetterFeedbackService;
import com.proof.coverletter.service.CoverLetterFeedbackService.ResumeFeedback;
import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.global.common.ProofException;
import com.proof.posting.repository.PostingRepository;
import com.proof.posting.service.PostingService;
import com.proof.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

class CoverLetterFeedbackServiceTest extends IntegrationTestSupport {

    private static final String EDITS = """
            {"reason_type": "EXPRESSION", "title": "막연한 표현", "before_text": "열심히 했습니다.",
             "after_text": "Spring으로 API를 만들었습니다.", "evidence_source": "지원자 원문"},
            {"reason_type": "TALENT", "title": "협업", "before_text": null,
             "after_text": "팀원과 코드를 검토했습니다.", "evidence_source": null}
            """;
    private static final String REQUIREMENTS = """
            {"kind": "REQUIRED", "keyword": "Docker", "verdict": "MISSING", "feedback": ""},
            {"kind": "REQUIRED", "keyword": "SQL", "verdict": "MISSING", "feedback": ""},
            {"kind": "REQUIRED", "keyword": "Spring", "verdict": "NEEDS_WORK", "feedback": "결과를 추가하세요"},
            {"kind": "PREFERRED", "keyword": "AWS", "verdict": "MISSING", "feedback": ""}
            """;

    @Autowired
    private CoverLetterFeedbackRepository feedbacks;
    @Autowired
    private PostingService postings;
    @Autowired
    private PostingRepository postingRepository;
    @Autowired
    private DocumentRepository documents;
    @Autowired
    private DocumentVersionRepository versions;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private EntityManager entityManager;

    private long documentId;
    private long versionId;
    private long postingId;

    @BeforeEach
    void setUp() {
        jdbc.update("INSERT INTO documents (user_id, title, doc_type) VALUES (?, '이력서', 'RESUME')", PERSONAL_ID);
        documentId = lastId();
        jdbc.update("INSERT INTO document_versions (document_id, version_no, extracted_cover_letter_text, parse_status)"
                + " VALUES (?, 1, '열심히 했습니다.', 'DONE')", documentId);
        versionId = lastId();
        jdbc.update("INSERT INTO postings (org_name, title, status) VALUES ('테스트 회사', '백엔드 개발자', 'OPEN')");
        postingId = lastId();
        insertRequirement(1);
    }

    @Test
    void 첨삭_결과를_저장하고_다시_조회한다() {
        CoverLetterFeedbackService service = service(success(EDITS));
        assertThat(service.savedFeedback(PERSONAL_ID, documentId, versionId, postingId)).isNull();

        review(service);
        ResumeFeedback saved = service.savedFeedback(PERSONAL_ID, documentId, versionId, postingId);

        assertThat(saved.createdAt()).isNotNull();
        assertThat(saved.result().edits()).containsExactly(
                new Edit("supplement", "막연한 표현", "근거: 지원자 원문", "열심히 했습니다.", "Spring으로 API를 만들었습니다."),
                new Edit("talent", "협업", "근거: 지원자 원문", null, "팀원과 코드를 검토했습니다."));
        assertThat(saved.result().guides()).containsExactly(new Guide("REQUIRED", "Spring", "결과를 추가하세요"));
        assertThat(saved.result().missing()).containsExactly("Docker", "SQL");
    }

    @Test
    void 새_추천_문장이_없으면_전에_받은_문장을_남기고_한_행만_유지한다() {
        CoverLetterFeedbackService service = service(success(EDITS), success(""));

        assertThat(review(service).editsKept()).isFalse();
        ResumeFeedback again = review(service);

        assertThat(again.editsKept()).isTrue();
        assertThat(again.result().edits()).hasSize(2);
        assertThat(countFeedbacks()).isEqualTo(1);
    }

    @Test
    void 다시_첨삭하다_실패하면_저장된_결과가_그대로_남는다() {
        CoverLetterFeedbackService service = service(success(EDITS), withServerError());
        review(service);

        assertThatThrownBy(() -> review(service)).isInstanceOf(ProofException.class);

        assertThat(service.savedFeedback(PERSONAL_ID, documentId, versionId, postingId).result().edits()).hasSize(2);
    }

    @Test
    void 공고_요건이_바뀌면_전_버전의_첨삭을_보여주지_않는다() {
        CoverLetterFeedbackService service = service(success(EDITS));
        review(service);

        jdbc.update("UPDATE postings SET current_version = 2 WHERE id = ?", postingId);
        insertRequirement(2);
        entityManager.clear();

        assertThat(service.savedFeedback(PERSONAL_ID, documentId, versionId, postingId)).isNull();
    }

    @Test
    void 다른_회원의_첨삭은_볼_수_없다() {
        CoverLetterFeedbackService service = service(success(EDITS));
        review(service);

        assertThatThrownBy(() -> service.savedFeedback(PERSONAL_ID + 1, documentId, versionId, postingId))
                .isInstanceOf(ProofException.class);
    }

    @Test
    void 이력서_버전을_지우면_첨삭_결과도_함께_지워진다() {
        review(service(success(EDITS)));

        jdbc.update("DELETE FROM document_versions WHERE id = ?", versionId);

        assertThat(countFeedbacks()).isZero();
    }

    // 저장한 값을 DB에서 다시 읽도록 영속성 컨텍스트를 비운다.
    private ResumeFeedback review(CoverLetterFeedbackService service) {
        ResumeFeedback result = service.reviewResume(PERSONAL_ID, documentId, versionId, postingId);
        entityManager.flush();
        entityManager.clear();
        return result;
    }

    private int countFeedbacks() {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM cover_letter_feedbacks WHERE posting_id = ?", Integer.class, postingId);
    }

    private void insertRequirement(int postingVersion) {
        jdbc.update("INSERT INTO requirements (posting_id, posting_version, kind, content, keyword)"
                + " VALUES (?, ?, 'REQUIRED', 'Spring 개발 경험', 'Spring')", postingId, postingVersion);
    }

    private static ResponseCreator success(String suggestions) {
        return withSuccess("""
                {"results": [{"id": "resume-intro", "suggestions": [%s], "requirements": [%s]}]}
                """.formatted(suggestions, REQUIREMENTS), MediaType.APPLICATION_JSON);
    }

    private CoverLetterFeedbackService service(ResponseCreator... responses) {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://python");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        for (ResponseCreator response : responses) {
            server.expect(requestTo("http://python/feedback")).andRespond(response);
        }
        return new CoverLetterFeedbackService(feedbacks, postings, postingRepository, documents, versions,
                builder.build(), transactionManager);
    }
}
