package com.proof.analysis.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proof.analysis.dto.AnalysisCreateRequest;
import com.proof.analysis.dto.AnalysisDetailResponse;
import com.proof.analysis.dto.AnalysisDetailResponse.Candidate;
import com.proof.analysis.dto.AnalysisDetailResponse.RequirementComparison;
import com.proof.analysis.dto.AnalysisDetailResponse.SelectedVersion;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.entity.ParseStatus;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.RequirementResponse;
import com.proof.posting.entity.RequirementKind;
import com.proof.posting.service.PostingService;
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
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);
    private static final int CANDIDATE_LIMIT = 3;

    private final PostingService postingService;
    private final DocumentVersionRepository documentVersions;
    private final TransactionTemplate readTransaction;
    private final RestClient pythonClient;

    public AnalysisService(
            PostingService postingService,
            DocumentVersionRepository documentVersions,
            PlatformTransactionManager transactionManager,
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String pythonBaseUrl) {
        this.postingService = postingService;
        this.documentVersions = documentVersions;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);

        // 기존 PDF·공고 연동과 같은 HTTP/1.1 설정으로 FastAPI를 호출한다.
        HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(15));

        this.pythonClient = RestClient.builder().baseUrl(pythonBaseUrl).requestFactory(requestFactory).build();
    }

    public AnalysisDetailResponse compare(Long userId, AnalysisCreateRequest request) {
        // 선택 순서를 유지하면서 중복 버전 ID를 제거한다.
        List<Long> versionIds = List.copyOf(new LinkedHashSet<>(request.documentVersionIds()));

        // 기존 공개 공고 조회를 재사용해 현재 공고 버전의 요건을 가져온다.
        PostingDetailResponse posting = postingService.detail(request.postingId());
        List<RequirementResponse> requirements = posting.getRequirements().stream().filter(requirement -> requirement.getKind() != RequirementKind.TALENT).toList();

        if (requirements.isEmpty()) {
            throw new ProofException(ErrorCode.CONFLICT, "비교할 공고 요건이 아직 없어요.");
        }

        List<SelectedVersion> selectedVersions = readTransaction.execute(
                status -> loadSelectedVersions(userId, versionIds));

        // DB 조회가 끝난 뒤 요건별로 Python에서 유사한 청크를 검색한다.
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

        return new AnalysisDetailResponse(posting.getId(), posting.getCurrentVersion(), selectedVersions, results);
    }

    private List<SelectedVersion> loadSelectedVersions(Long userId, List<Long> versionIds) {
        Map<Long, DocumentVersion> versionsById = documentVersions.findAllById(versionIds)
                .stream().collect(Collectors.toMap(DocumentVersion::getId, Function.identity()));

        List<SelectedVersion> selectedVersions = new ArrayList<>();
        for (Long versionId : versionIds) {DocumentVersion version = versionsById.get(versionId);

            // 요청에 담긴 모든 버전의 소유권과 추출 상태를 서버에서 다시 확인한다.
            if (version == null || !userId.equals(version.getDocument().getUser().getId())) {
                throw new ProofException(ErrorCode.NOT_FOUND, "선택한 자료 버전을 찾을 수 없어요.");
            }

            if (version.getParseStatus() != ParseStatus.DONE) {
                throw new ProofException(ErrorCode.CONFLICT, "추출이 완료된 자료 버전만 비교할 수 있어요.");
            }

            selectedVersions.add(new SelectedVersion(
                    version.getId(),
                    version.getDocument().getTitle(),
                    version.getVersionNo(),
                    version.getFileName()));
        }

        return selectedVersions;
    }

    private List<Candidate> searchCandidates(
            Long postingId, RequirementResponse requirement, List<Long> versionIds) {
        try {
            // 요건 문장을 검색어로 보내고 선택한 자료 안에서 상위 3개 문단을 받는다.
            List<PythonSearchHit> hits = pythonClient.post()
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

            return hits.stream().map(hit -> new Candidate(hit.versionId(), hit.chunkIndex(), hit.content(), hit.similarity())).toList();
        } catch (RestClientException exception) {
            log.warn("공고 근거 검색 실패: postingId={}, requirementId={}",
                    postingId, requirement.getId(), exception);
            throw new ProofException(
                    ErrorCode.INTERNAL_ERROR, "자료 비교 중 검색 서버에 연결하지 못했어요.");
        }
    }

    // Python의 기존 응답 필드명을 Spring 내부에서 사용하는 이름으로 연결한다.
    private record PythonSearchHit(
            @JsonProperty("버전ID") Long versionId,
            @JsonProperty("청크번호") Integer chunkIndex,
            @JsonProperty("원문") String content,
            @JsonProperty("유사도") Double similarity
    ) {}
}