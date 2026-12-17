package com.proof.posting.service;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import com.proof.global.config.AsyncConfig;
import com.proof.global.file.FileStorage;
import com.proof.posting.entity.PostingAnalysisStatus;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;

@Service
public class PostingAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(PostingAnalysisService.class);

    private final PostingRepository postingRepository;
    private final FileStorage storage;
    private final TransactionTemplate lookupTransaction;
    private final TransactionTemplate statusTransaction;
    private final RestClient pythonClient;

    public PostingAnalysisService(
            PostingRepository postingRepository,
            FileStorage storage,
            PlatformTransactionManager transactionManager,
            @Qualifier("pythonClient") RestClient pythonClient) {
        this.postingRepository = postingRepository;
        this.storage = storage;

        // 게시 커밋 이후 별도의 읽기 트랜잭션에서 현재 공고를 확인한다.
        this.lookupTransaction = new TransactionTemplate(transactionManager);
        this.lookupTransaction.setReadOnly(true);
        this.lookupTransaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        // 분석이 끝난 뒤 결과 상태를 별도 트랜잭션에서 저장한다.
        this.statusTransaction = new TransactionTemplate(transactionManager);
        this.statusTransaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        this.pythonClient = pythonClient;
    }

    public record PostingPublished(Long postingId, int postingVersion, boolean useOriginal) {
    }

    private record AnalysisSource(String fileKey) {
    }

    // 게시가 확정된 뒤 대기 큐에 넣고, 차례가 되면 Python에 공고 분석을 요청한다.
    @Async(AsyncConfig.ANALYSIS_EXECUTOR)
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
            if (event.useOriginal() && StringUtils.hasText(source.fileKey())) {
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
                finish(event, PostingAnalysisStatus.FAILED);
                return;
            }

            // 요건을 하나도 찾지 못하면 매칭률을 계산할 수 없어 실패로 본다.
            finish(event, result.get("요건수") > 0
                    ? PostingAnalysisStatus.DONE : PostingAnalysisStatus.FAILED);

            log.info("공고 요건 추출 완료: postingId={}, version={}, requirements={}",
                    event.postingId(), event.postingVersion(), result.get("요건수"));
        } catch (IOException | RuntimeException exception) {
            log.warn("공고 요건 추출 요청 실패: postingId={}, version={}",
                    event.postingId(), event.postingVersion(), exception);
            finish(event, PostingAnalysisStatus.FAILED);
        }
    }

    private void finish(PostingPublished event, PostingAnalysisStatus status) {
        statusTransaction.executeWithoutResult(transaction ->
                postingRepository.finishAnalysis(
                        event.postingId(), event.postingVersion(), status));
    }
}