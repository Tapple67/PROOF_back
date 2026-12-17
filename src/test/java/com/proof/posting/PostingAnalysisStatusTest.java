package com.proof.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import com.proof.global.file.FileStorage;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;
import com.proof.posting.service.PostingAnalysisService;
import com.proof.posting.service.PostingAnalysisService.PostingPublished;
import com.proof.posting.service.PostingService;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;

/** 공고 분석 상태 저장 (Python 응답은 가짜로 만든다) */
class PostingAnalysisStatusTest extends IntegrationTestSupport {

    private static final String TITLE = "분석 상태 테스트 공고";

    @Autowired
    private PostingService postingService;

    @Autowired
    private PostingRepository postingRepository;

    @Autowired
    private FileStorage storage;

    @Autowired
    private PlatformTransactionManager transactionManager;

    // 상태를 별도 트랜잭션에서 저장하는 테스트는 공고를 실제로 커밋하므로 직접 지운다.
    @AfterEach
    void deleteTestPosting() {
        jdbc.update("DELETE FROM postings WHERE title = ?", TITLE);
    }

    @Test
    void 게시하면_분석_중이고_임시저장은_비어_있다() {
        LoginUser me = new LoginUser(COMPANY_USER_ID, UserRole.COMPANY, COMPANY_ID);

        assertThat(status(postingService.create(me, request(PostingStatus.OPEN)))).isEqualTo("PENDING");
        assertThat(status(postingService.create(me, request(PostingStatus.DRAFT)))).isNull();
    }

    @ParameterizedTest
    @CsvSource({"3, DONE", "0, FAILED"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 요건을_찾았는지에_따라_완료와_실패로_나뉜다(int count, String expected) {
        long id = insertPosting(1);

        analyze(id, 1, withSuccess("{\"공고버전\": 1, \"요건수\": " + count + "}", MediaType.APPLICATION_JSON));

        assertThat(status(id)).isEqualTo(expected);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void Python이_실패하면_실패로_저장한다() {
        long id = insertPosting(1);

        analyze(id, 1, withServerError());

        assertThat(status(id)).isEqualTo("FAILED");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void 분석하는_동안_수정된_공고는_이전_결과로_덮어쓰지_않는다() {
        long id = insertPosting(1);

        analyze(id, 1, request -> {
            jdbc.update("UPDATE postings SET current_version = 2 WHERE id = ?", id);
            return withServerError().createResponse(request);
        });

        assertThat(status(id)).isEqualTo("PENDING");
    }

    private void analyze(long id, int version, ResponseCreator response) {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://python");
        MockRestServiceServer.bindTo(builder).build()
                .expect(requestTo("http://python/embedding/postings")).andRespond(response);

        new PostingAnalysisService(postingRepository, storage, transactionManager, builder.build())
                .analyzePosting(new PostingPublished(id, version, false));
    }

    private PostingCreateRequest request(PostingStatus status) {
        PostingCreateRequest request = new PostingCreateRequest();
        request.setTitle(TITLE);
        request.setJobCategory("백엔드");
        request.setCareerLevel("신입");
        request.setEmploymentType("정규직");
        request.setLocation("서울");
        request.setDescription("Java와 Spring Boot로 예약 서비스 API를 함께 개발할 신입 개발자를 찾습니다. JPA 사용 경험이 있으면 좋습니다.");
        request.setStatus(status);
        return request;
    }

    private long insertPosting(int version) {
        return jdbc.queryForObject("""
                INSERT INTO postings (company_id, org_name, title, status, analysis_status, current_version)
                VALUES (?, '테스트 기업', ?, 'OPEN', 'PENDING', ?) RETURNING id
                """, Long.class, COMPANY_ID, TITLE, version);
    }

    private String status(long id) {
        return jdbc.queryForObject("SELECT analysis_status FROM postings WHERE id = ?", String.class, id);
    }
}
