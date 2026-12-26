package com.proof.recommendation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.proof.document.repository.DocumentVersionRepository;
import com.proof.posting.repository.PostingRepository;
import com.proof.recommendation.dto.RecommendationRequest;
import com.proof.recommendation.dto.RecommendationResponse;
import com.proof.recommendation.service.RecommendationService;
import com.proof.support.IntegrationTestSupport;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

class RecommendationServiceTest extends IntegrationTestSupport {

    @Autowired
    private DocumentVersionRepository versions;
    @Autowired
    private PostingRepository postings;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void 이미_보여준_공고를_파이썬에_넘기고_더_있는지_돌려준다() {
        jdbc.update("INSERT INTO documents (user_id, title, doc_type) VALUES (?, '이력서', 'RESUME')", PERSONAL_ID);
        jdbc.update("INSERT INTO document_versions (document_id, version_no, parse_status) VALUES (?, 1, 'DONE')", lastId());
        long versionId = lastId();
        jdbc.update("INSERT INTO postings (org_name, title, status) VALUES ('테스트 회사', '백엔드 개발자', 'OPEN')");
        long postingId = lastId();

        RestClient.Builder builder = RestClient.builder().baseUrl("http://python");
        MockRestServiceServer python = MockRestServiceServer.bindTo(builder).build();
        python.expect(requestTo("http://python/rag/recommendations"))
                .andExpect(jsonPath("$.exclude_posting_ids[0]").value(7))
                .andRespond(withSuccess("""
                        {"recommendation_id": 3, "has_more": true, "results": [{"analysis_id": 1, "posting_id": %d,
                         "posting_version": 1, "match_rate": 80.0, "matched_count": 4, "evaluated_count": 5}]}
                        """.formatted(postingId), MediaType.APPLICATION_JSON));

        RecommendationResponse response =
                new RecommendationService(versions, postings, transactionManager, builder.build())
                        .recommend(PERSONAL_ID, new RecommendationRequest(List.of(versionId), List.of(7L)));

        python.verify();
        assertThat(response.hasMore()).isTrue();
        assertThat(response.results()).extracting(RecommendationResponse.PostingMatch::postingId)
                .containsExactly(postingId);
    }

    @Test
    void 제외할_공고가_없는_요청은_빈_목록으로_받는다() {
        assertThat(new RecommendationRequest(List.of(1L), null).excludePostingIds()).isEmpty();
    }
}
