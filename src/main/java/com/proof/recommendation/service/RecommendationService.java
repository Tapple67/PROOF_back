package com.proof.recommendation.service;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.entity.ParseStatus;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;
import com.proof.recommendation.dto.RecommendationRequest;
import com.proof.recommendation.dto.RecommendationResponse;
import com.proof.recommendation.dto.RecommendationResponse.PostingMatch;

@Service
public class RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);

    private final DocumentVersionRepository documentVersions;
    private final PostingRepository postings;
    private final TransactionTemplate readTransaction;
    private final RestClient pythonClient;

    public RecommendationService(
            DocumentVersionRepository documentVersions,
            PostingRepository postings,
            PlatformTransactionManager transactionManager,
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String pythonBaseUrl) {
        this.documentVersions = documentVersions;
        this.postings = postings;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);

        // 기존 공고 분석과 같은 HTTP/1.1 방식으로 Python을 호출한다.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(120));

        this.pythonClient = RestClient.builder()
                .baseUrl(pythonBaseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    public RecommendationResponse recommend(Long userId, RecommendationRequest request) {
        List<Long> versionIds =
                List.copyOf(new LinkedHashSet<>(request.documentVersionIds()));

        readTransaction.executeWithoutResult(
                status -> validateSelectedVersions(userId, versionIds));

        // Gemini 응답을 기다리는 동안 Spring의 DB 트랜잭션을 잡아두지 않는다.
        PythonRecommendation response = requestRecommendation(versionIds);

        return new RecommendationResponse(
                response.recommendationId(), loadPostingMatches(response.results()));
    }

    private void validateSelectedVersions(Long userId, List<Long> versionIds) {
        List<DocumentVersion> versions = documentVersions.findAllById(versionIds);

        if (versions.size() != versionIds.size()) {
            throw new ProofException(
                    ErrorCode.NOT_FOUND, "선택한 자료 버전을 찾을 수 없어요.");
        }

        for (DocumentVersion version : versions) {
            if (!userId.equals(version.getDocument().getUser().getId())) {
                throw new ProofException(
                        ErrorCode.NOT_FOUND, "선택한 자료 버전을 찾을 수 없어요.");
            }
            if (version.getParseStatus() != ParseStatus.DONE) {
                throw new ProofException(
                        ErrorCode.CONFLICT, "추출이 완료된 자료 버전만 추천에 사용할 수 있어요.");
            }
        }
    }

    private PythonRecommendation requestRecommendation(List<Long> versionIds) {
        try {
            PythonRecommendation response = pythonClient.post()
                    .uri("/rag/recommendations")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("version_ids", versionIds))
                    .retrieve()
                    .body(PythonRecommendation.class);

            if (response == null || response.recommendationId() == null
                    || response.results() == null) {
                throw new ProofException(
                        ErrorCode.INTERNAL_ERROR, "추천 서버의 응답을 확인할 수 없어요.");
            }
            return response;
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().value() == HttpStatus.BAD_REQUEST.value()) {
                throw new ProofException(
                        ErrorCode.VALIDATION_FAILED,
                        "추천에 사용할 자료를 확인해 주세요. 이력서·포트폴리오는 각각 한 버전, "
                                + "GitHub는 저장소마다 한 버전을 선택할 수 있어요.");
            }

            log.warn("추천 API 응답 오류: status={}", exception.getStatusCode());
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "공고 추천에 실패했어요.");
        } catch (RestClientException exception) {
            log.warn("추천 서버 요청 실패", exception);
            throw new ProofException(
                    ErrorCode.INTERNAL_ERROR, "추천 서버에 연결하지 못했어요.");
        }
    }

    private List<PostingMatch> loadPostingMatches(List<PythonPostingMatch> results) {
        List<Long> postingIds = results.stream()
                .map(PythonPostingMatch::postingId)
                .distinct()
                .toList();

        Map<Long, Posting> postingsById = postings.findAllById(postingIds)
                .stream()
                .collect(Collectors.toMap(Posting::getId, Function.identity()));

        // Python이 반환한 매칭률 순서를 유지하고, 현재 게시 중인 동일 버전의 공고를 표시한다.
        List<PostingMatch> matches = new ArrayList<>();
        for (PythonPostingMatch result : results) {
            Posting posting = postingsById.get(result.postingId());
            if (posting == null || posting.getStatus() != PostingStatus.OPEN
                    || !posting.getCurrentVersion().equals(result.postingVersion())) {
                continue;
            }

            matches.add(new PostingMatch(
                    result.analysisId(),
                    posting.getId(),
                    result.postingVersion(),
                    posting.getTitle(),
                    posting.getOrgName(),
                    result.matchRate(),
                    result.matchedCount(),
                    result.evaluatedCount()));
        }
        return matches;
    }

    // Python 응답의 필드명은 이 서비스 안에서만 사용한다.
    private record PythonRecommendation(
            @JsonProperty("recommendation_id") Long recommendationId,
            List<PythonPostingMatch> results
    ) {
    }

    private record PythonPostingMatch(
            @JsonProperty("analysis_id") Long analysisId,
            @JsonProperty("posting_id") Long postingId,
            @JsonProperty("posting_version") Integer postingVersion,
            @JsonProperty("match_rate") BigDecimal matchRate,
            @JsonProperty("matched_count") Integer matchedCount,
            @JsonProperty("evaluated_count") Integer evaluatedCount
    ) {
    }
}