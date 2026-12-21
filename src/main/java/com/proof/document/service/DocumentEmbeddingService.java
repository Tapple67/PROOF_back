package com.proof.document.service;

import com.proof.document.entity.ParseStatus;
import com.proof.global.config.AsyncConfig;
import com.proof.global.file.FileStorage;
import java.io.IOException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

@Service
public class DocumentEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(DocumentEmbeddingService.class);

    private final FileStorage storage;
    private final RestClient pythonClient;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate statusTransaction;

    public DocumentEmbeddingService(
            FileStorage storage,
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager,
            @Qualifier("pythonClient") RestClient pythonClient) {
        this.storage = storage;
        this.jdbcTemplate = jdbcTemplate;

        this.pythonClient = pythonClient;

        // 문서 등록이 커밋된 뒤 추출 상태를 별도 트랜잭션에서 갱신한다.
        this.statusTransaction = new TransactionTemplate(transactionManager);
        this.statusTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // 저장된 PDF 또는 README의 문서 버전 ID와 파일 저장 키를 전달한다.
    public record DocumentVersionSaved(Long versionId, String storageKey) {}

    // 문서 버전이 DB에 커밋된 뒤 대기 큐에 넣고, 차례가 되면 Python에 임베딩을 요청한다.
    @Async(AsyncConfig.ANALYSIS_EXECUTOR)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void embedDocument(DocumentVersionSaved event) {
        ParseStatus status;
        try {
            int savedCount = ingestDocument(event.versionId(), event.storageKey());
            status = savedCount > 0 ? ParseStatus.DONE : ParseStatus.FAILED;
        } catch (IOException | RuntimeException e) {
            log.warn("문서 임베딩 요청 실패: versionId={}", event.versionId(), e);
            status = ParseStatus.FAILED;
        }
        updateStatus(event.versionId(), status);
    }

    private int ingestDocument(Long versionId, String storageKey) throws IOException {
        // 저장 키를 Python이 읽을 수 있는 위치로 바꾼다 (로컬: 절대 경로 · S3: s3://버킷/키).
        // 파일은 암호화돼 있고 Python이 같은 키로 직접 복호화한다.
        String location = storage.locate(storageKey);

        // Python에 파일 위치와 document_versions의 PK를 전달한다.
        Map<String, Integer> response = pythonClient.post()
                .uri("/embedding/documents")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("version_id", versionId, "s3_key", location))
                .retrieve()
                .body(new ParameterizedTypeReference<Map<String, Integer>>() {});

        // Python이 반환한 청크 저장 건수를 확인한다.
        Integer savedCount = response == null ? null : response.get("저장건수");
        if (savedCount == null || savedCount < 0) {
            throw new IllegalStateException("Python 응답에 유효한 저장건수가 없습니다.");
        }
        return savedCount;
    }

    // 아직 대기 중인 문서 버전만 완료 또는 실패로 갱신한다.
    private void updateStatus(Long versionId, ParseStatus status) {
        statusTransaction.executeWithoutResult(transaction ->
                jdbcTemplate.update("""
                        UPDATE document_versions
                        SET parse_status = ?
                        WHERE id = ? AND parse_status = ?
                        """, status.name(), versionId, ParseStatus.PENDING.name()));
    }
}