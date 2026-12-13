package com.proof.posting.service;

import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.proof.global.file.FileStorage;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;

@Service
public class PostingAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(PostingAnalysisService.class);

    private final PostingRepository postingRepository;
    private final FileStorage storage;
    private final TransactionTemplate lookupTransaction;
    private final RestClient pythonClient;

    public PostingAnalysisService(
            PostingRepository postingRepository,
            FileStorage storage,
            PlatformTransactionManager transactionManager,
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String baseUrl) {
        this.postingRepository = postingRepository;
        this.storage = storage;

        // 게시 커밋 이후 별도의 읽기 트랜잭션에서 현재 공고를 확인한다.
        this.lookupTransaction = new TransactionTemplate(transactionManager);
        this.lookupTransaction.setReadOnly(true);
        this.lookupTransaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        // 기존 문서 분석과 같은 HTTP/1.1 방식으로 Python을 호출한다.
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

    public record PostingPublished(Long postingId, int postingVersion) {
    }

    private record AnalysisSource(String fileKey) {
    }

    // 게시가 확정된 뒤 Python에 공고 분석을 요청한다.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void analyzePosting(PostingPublished event) {
        try {
            AnalysisSource source = lookupTransaction.execute(transaction ->
                    postingRepository.findByIdAndStatus(event.postingId(), PostingStatus.OPEN)
                            .filter(posting -> Integer.valueOf(event.postingVersion())
                                    .equals(posting.getCurrentVersion()))
                            .map(posting -> new AnalysisSource(posting.getOriginalFileKey()))
                            .orElse(null));

            if (source == null) {
                log.info("게시 상태 또는 버전 변경으로 분석 생략: postingId={}, version={}",
                        event.postingId(), event.postingVersion());
                return;
            }

            Map<String, Object> request = new HashMap<>();
            request.put("posting_id", event.postingId());
            request.put("posting_version", event.postingVersion());

            // 첨부 공고는 같은 PC의 Python이 읽을 수 있는 절대 경로를 전달한다.
            if (StringUtils.hasText(source.fileKey())) {
                String absolutePath = storage.read(source.fileKey())
                        .getFile()
                        .toPath()
                        .toRealPath()
                        .toString();
                request.put("s3_key", absolutePath);
            }

            Map<String, Integer> result = pythonClient.post()
                    .uri("/embedding/postings")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(new ParameterizedTypeReference<Map<String, Integer>>() {});

            if (result == null
                    || !Integer.valueOf(event.postingVersion()).equals(result.get("공고버전"))
                    || result.get("요건수") == null) {
                log.warn("공고 분석 응답 확인 필요: postingId={}, version={}",
                        event.postingId(), event.postingVersion());
                return;
            }

            log.info("공고 요건 추출 완료: postingId={}, version={}, requirements={}",
                    event.postingId(), event.postingVersion(), result.get("요건수"));
        } catch (IOException | RuntimeException exception) {
            log.warn("공고 요건 추출 요청 실패: postingId={}, version={}",
                    event.postingId(), event.postingVersion(), exception);
        }
    }
}