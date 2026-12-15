package com.proof.analysis.service;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proof.analysis.dto.AnalysisCreateRequest;
import com.proof.analysis.dto.AnalysisDetailResponse;
import com.proof.analysis.dto.AnalysisDetailResponse.Candidate;
import com.proof.analysis.dto.AnalysisDetailResponse.RequirementComparison;
import com.proof.analysis.dto.AnalysisDetailResponse.SelectedVersion;
import com.proof.analysis.dto.PostingMatchResponse;
import com.proof.analysis.dto.PostingMatchResponse.RequirementMatch;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.entity.ParseStatus;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.RequirementResponse;
import com.proof.posting.entity.RequirementKind;
import com.proof.posting.service.PostingService;

@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);
    private static final int CANDIDATE_LIMIT = 3;

    private final PostingService postingService;
    private final DocumentVersionRepository documentVersions;
    private final TransactionTemplate readTransaction;
    private final RestClient searchClient;
    private final RestClient matchClient;

    public AnalysisService(
            PostingService postingService,
            DocumentVersionRepository documentVersions,
            PlatformTransactionManager transactionManager,
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String pythonBaseUrl) {
        this.postingService = postingService;
        this.documentVersions = documentVersions;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);

        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        // 문단 검색과 Gemini 판정에 서로 다른 응답 대기 시간을 적용한다.
        this.searchClient = buildClient(pythonBaseUrl, httpClient, Duration.ofSeconds(15));
        this.matchClient = buildClient(pythonBaseUrl, httpClient, Duration.ofSeconds(120));
    }

    private static RestClient buildClient(
            String baseUrl, HttpClient httpClient, Duration readTimeout) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(readTimeout);

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    public AnalysisDetailResponse compare(Long userId, AnalysisCreateRequest request) {
        List<Long> versionIds = distinctVersionIds(request);
        PostingDetailResponse posting = postingService.detail(request.postingId());

        List<RequirementResponse> requirements = posting.getRequirements()
                .stream()
                .filter(requirement -> requirement.getKind() != RequirementKind.TALENT)
                .toList();

        if (requirements.isEmpty()) {
            throw new ProofException(ErrorCode.CONFLICT, "비교할 공고 요건이 아직 없어요.");
        }

        List<SelectedVersion> selectedVersions = readTransaction.execute(
                status -> loadSelectedVersions(userId, versionIds));

        List<RequirementComparison> results = new ArrayList<>();
        for (RequirementResponse requirement : requirements) {
            List<Candidate> candidates = searchCandidates(
                    posting.getId(), requirement, versionIds);
            results.add(new RequirementComparison(
                    requirement.getId(),
                    requirement.getKind(),
                    requirement.getContent(),
                    candidates));
        }

        return new AnalysisDetailResponse(
                posting.getId(), posting.getCurrentVersion(), selectedVersions, results);
    }

    public PostingMatchResponse match(Long userId, AnalysisCreateRequest request) {
        List<Long> versionIds = distinctVersionIds(request);
        PostingDetailResponse posting = postingService.detail(request.postingId());

        List<SelectedVersion> selectedVersions = readTransaction.execute(
                status -> loadSelectedVersions(userId, versionIds));

        // 로그인한 사용자 ID와 DB에서 조회한 공고 버전을 Python으로 전달한다.
        PythonMatchResponse result = requestPostingMatch(userId, posting, versionIds);

        return new PostingMatchResponse(
                result.analysisId(),
                result.postingId(),
                result.postingVersion(),
                result.matchRate(),
                result.matchedCount(),
                result.evaluatedCount(),
                selectedVersions,
                result.results());
    }

    private static List<Long> distinctVersionIds(AnalysisCreateRequest request) {
        return List.copyOf(new LinkedHashSet<>(request.documentVersionIds()));
    }

    private List<SelectedVersion> loadSelectedVersions(Long userId, List<Long> versionIds) {
        Map<Long, DocumentVersion> versionsById = documentVersions.findAllById(versionIds)
                .stream()
                .collect(Collectors.toMap(DocumentVersion::getId, Function.identity()));

        List<SelectedVersion> selectedVersions = new ArrayList<>();
        for (Long versionId : versionIds) {
            DocumentVersion version = versionsById.get(versionId);

            if (version == null || !userId.equals(version.getDocument().getUser().getId())) {
                throw new ProofException(
                        ErrorCode.NOT_FOUND, "선택한 자료 버전을 찾을 수 없어요.");
            }

            if (version.getParseStatus() != ParseStatus.DONE) {
                throw new ProofException(
                        ErrorCode.CONFLICT, "추출이 완료된 자료 버전만 비교할 수 있어요.");
            }

            selectedVersions.add(new SelectedVersion(
                    version.getId(),
                    version.getDocument().getTitle(),
                    version.getVersionNo(),
                    version.getFileName()));
        }

        return selectedVersions;
    }

    private PythonMatchResponse requestPostingMatch(
            Long userId, PostingDetailResponse posting, List<Long> versionIds) {
        try {
            PythonMatchResponse result = matchClient.post()
                    .uri("/rag/posting-match")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "user_id", userId,
                            "posting_id", posting.getId(),
                            "posting_version", posting.getCurrentVersion(),
                            "version_ids", versionIds))
                    .retrieve()
                    .body(PythonMatchResponse.class);

            if (result == null || result.analysisId() == null || result.results() == null
                    || !Objects.equals(posting.getId(), result.postingId())
                    || !Objects.equals(posting.getCurrentVersion(), result.postingVersion())) {
                throw new ProofException(
                        ErrorCode.INTERNAL_ERROR, "매칭 서버의 응답을 확인할 수 없어요.");
            }

            return result;
        } catch (RestClientResponseException exception) {
            switch (exception.getStatusCode().value()) {
                case 400 -> throw new ProofException(
                        ErrorCode.VALIDATION_FAILED, "선택한 자료에서 분석할 문단을 찾지 못했어요.");
                case 404 -> throw new ProofException(
                        ErrorCode.NOT_FOUND, "게시 중인 공고를 찾을 수 없어요.");
                case 409 -> throw new ProofException(
                        ErrorCode.CONFLICT,
                        "공고 버전이 바뀌었거나 평가할 요건이 아직 준비되지 않았어요.");
                default -> {
                    log.warn("공고 매칭 응답 오류: postingId={}, status={}",
                            posting.getId(), exception.getStatusCode());
                    throw new ProofException(
                            ErrorCode.INTERNAL_ERROR, "공고 매칭을 완료하지 못했어요.");
                }
            }
        } catch (RestClientException exception) {
            log.warn("공고 매칭 서버 요청 실패: postingId={}", posting.getId(), exception);
            throw new ProofException(
                    ErrorCode.INTERNAL_ERROR, "공고 매칭 서버에 연결하지 못했어요.");
        }
    }

    private List<Candidate> searchCandidates(
            Long postingId, RequirementResponse requirement, List<Long> versionIds) {
        try {
            // 기존 비교 기능은 요건마다 가까운 문단을 최대 세 개 검색한다.
            List<PythonSearchHit> hits = searchClient.post()
                    .uri("/embedding/search")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "query", requirement.getContent(),
                            "version_ids", versionIds,
                            "limit", CANDIDATE_LIMIT))
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<PythonSearchHit>>() {});

            if (hits == null) {
                throw new ProofException(
                        ErrorCode.INTERNAL_ERROR, "검색 서버에서 응답을 받지 못했어요.");
            }

            return hits.stream()
                    .map(hit -> new Candidate(
                            hit.versionId(), hit.chunkIndex(), hit.content(), hit.similarity()))
                    .toList();
        } catch (RestClientException exception) {
            log.warn("공고 근거 검색 실패: postingId={}, requirementId={}",
                    postingId, requirement.getId(), exception);
            throw new ProofException(
                    ErrorCode.INTERNAL_ERROR, "자료 비교 중 검색 서버에 연결하지 못했어요.");
        }
    }

    private record PythonSearchHit(
            @JsonProperty("버전ID") Long versionId,
            @JsonProperty("청크번호") Integer chunkIndex,
            @JsonProperty("원문") String content,
            @JsonProperty("유사도") Double similarity
    ) {
    }

    private record PythonMatchResponse(
            @JsonProperty("analysis_id") Long analysisId,
            @JsonProperty("posting_id") Long postingId,
            @JsonProperty("posting_version") Integer postingVersion,
            @JsonProperty("match_rate") BigDecimal matchRate,
            @JsonProperty("matched_count") Integer matchedCount,
            @JsonProperty("evaluated_count") Integer evaluatedCount,
            List<RequirementMatch> results
    ) {
    }
}