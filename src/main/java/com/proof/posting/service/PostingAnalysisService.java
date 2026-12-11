package com.proof.posting.service;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class PostingAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(PostingAnalysisService.class);

    private final RestClient pythonClient;

    public PostingAnalysisService(
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String baseUrl) {

        // PDF 연동에서 확인한 HTTP/1.1 설정을 공고 요청에도 적용한다.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(120));

        this.pythonClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    // 게시된 공고의 ID와 이번에 분석할 버전 번호를 전달한다.
    public record PostingPublished(Long postingId, int postingVersion) {}

    // 공고 트랜잭션이 커밋된 뒤 Python에 요건 추출을 요청한다.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void analyzePosting(PostingPublished event) {
        try {
            Map<String, Integer> result = pythonClient.post()
                    .uri("/embedding/postings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "posting_id", event.postingId(),
                            "posting_version", event.postingVersion()))
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Integer>>() {});

            // 응답의 버전과 요건 수를 확인해 분석 결과를 로그에 남긴다.
            if (result == null
                    || !Integer.valueOf(event.postingVersion()).equals(result.get("공고버전"))
                    || result.get("요건수") == null) {
                log.warn("공고 요건 추출 응답 확인 필요: postingId={}, postingVersion={}",
                        event.postingId(), event.postingVersion());
                return;
            }

            log.info("공고 요건 추출 완료: postingId={}, postingVersion={}, requirements={}",
                    event.postingId(), event.postingVersion(), result.get("요건수"));
        } catch (RestClientException e) {
            // 이미 게시된 공고는 유지하고 Python 호출 실패를 기록한다.
            log.warn("공고 요건 추출 요청 실패: postingId={}, postingVersion={}",
                    event.postingId(), event.postingVersion(), e);
        }
    }
}