package com.proof.application.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proof.analysis.entity.Analysis;
import com.proof.analysis.entity.AnalysisStatus;
import com.proof.analysis.repository.AnalysisRepository;
import com.proof.analysis.repository.RequirementResultRepository;
import com.proof.application.dto.ApplicationDetailResponse;
import com.proof.application.dto.ApplicationDetailResponse.EvidenceItem;
import com.proof.application.dto.ApplicationDetailResponse.RequirementReview;
import com.proof.application.dto.ApplicationStatusUpdateRequest;
import com.proof.application.dto.ApplicationSubmitRequest;
import com.proof.application.entity.Application;
import com.proof.application.repository.ApplicationRepository;
import com.proof.company.entity.Company;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class ApplicationService {
    private final ApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final PostingRepository postingRepository;
    private final AnalysisRepository analysisRepository;
    private final RequirementResultRepository requirementResultRepository;

    // 전체 지원 수 (관리자 대시보드)
    @Transactional(readOnly = true)
    public long countAll() {
        return applicationRepository.count();
    }

    // 본인의 해당 공고 분석으로 지원서를 제출하고 생성된 지원서 ID를 반환
    @Transactional
    public Long submit(LoginUser me, Long postingId, ApplicationSubmitRequest request) {
        if (me == null) {
            throw new ProofException(
                    ErrorCode.UNAUTHORIZED,
                    ErrorCode.UNAUTHORIZED.getMessage(),
                    List.of());
        }
        requireSubmittable(postingId, request.getAnalysisId());

        try {
            return applicationRepository
                    .insertSubmission(postingId, me.userId(), request.getAnalysisId())
                    .orElseThrow(() -> new ProofException(
                            ErrorCode.VALIDATION_FAILED,
                            ErrorCode.VALIDATION_FAILED.getMessage(),
                            List.of(new ApiResponse.FieldErrorDetail(
                                    "analysisId",
                                    "본인이 해당 공고에 대해 수행한 분석을 선택해 주세요."))));
        } catch (DataIntegrityViolationException ex) {
            // 같은 공고에 같은 회원이 다시 제출한 경우에만 중복 지원으로 처리
            if (ex.getCause() instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())
                    && "uk_applications_posting_id_user_id"
                            .equals(violation.getConstraintName())) {
                throw new ProofException(
                        ErrorCode.CONFLICT,
                        "이미 지원한 공고입니다.",
                        List.of());
            }
            throw ex;
        }
    }

    // 지금 지원을 받는 공고인지, 현재 공고 내용으로 매칭률까지 계산된 분석인지 확인
    private void requireSubmittable(Long postingId, Long analysisId) {
        // 확인하는 동안 공고가 수정·숨김 처리되지 않게 행을 잠근다
        Posting posting = postingRepository.findForUpdate(postingId)
                .filter(item -> item.getStatus() == PostingStatus.OPEN
                        || item.getStatus() == PostingStatus.CLOSED)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND, "지원할 수 있는 공고를 찾지 못했어요.", List.of()));

        // 기업이 직접 마감했거나 마감일이 지난 공고
        if (posting.getStatus() == PostingStatus.CLOSED
                || (posting.getCloseAt() != null && posting.getCloseAt().isBefore(LocalDateTime.now()))) {
            throw new ProofException(ErrorCode.CONFLICT, "지원이 마감된 공고예요.", List.of());
        }

        // 본인 분석인지는 제출 쿼리에서 확인하므로 여기서는 찾은 분석의 상태만 본다
        Analysis analysis = analysisRepository.findById(analysisId).orElse(null);
        if (analysis == null) return;

        if (!Objects.equals(analysis.getPostingVersion(), posting.getCurrentVersion())) {
            throw new ProofException(
                    ErrorCode.CONFLICT, "공고 내용이 바뀌었어요. 매칭률을 다시 계산해 주세요.", List.of());
        }

        if (analysis.getStatus() != AnalysisStatus.DONE
                || analysis.getMatchRate() == null
                || analysis.getEvaluatedCount() == null
                || analysis.getEvaluatedCount() == 0) {
            throw new ProofException(
                    ErrorCode.CONFLICT, "매칭률 계산이 끝난 결과로만 지원할 수 있어요.", List.of());
        }
    }

    // 로그인한 본인이 제출한 지원서만 최근 제출 순으로 조회 (숨김·마감된 공고도 지원 기록은 유지)
    @Transactional(readOnly = true)
    public List<ApplicationDetailResponse> myList(LoginUser me) {
        if (me == null) {
            throw new ProofException(
                    ErrorCode.UNAUTHORIZED,
                    ErrorCode.UNAUTHORIZED.getMessage(),
                    List.of());
        }

        return applicationRepository
                .findAllByUser_IdOrderBySubmittedAtDescIdDesc(me.userId())
                .stream()
                .map(ApplicationDetailResponse::mine)
                .toList();
    }

    // 자사 공고의 지원자 정보와 제출 당시 분석 결과 및 누락 요건 조회
    @Transactional(readOnly = true)
    public List<ApplicationDetailResponse> list(LoginUser me, Long postingId) {
        Long companyId = requireCompanyId(me);

        Posting posting = postingRepository.findById(postingId)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        Company owner = posting.getCompany();
        if (owner == null || !companyId.equals(owner.getId())) {
            throw new ProofException(
                    ErrorCode.FORBIDDEN,
                    ErrorCode.FORBIDDEN.getMessage(),
                    List.of());
        }

        List<Application> applications = applicationRepository
                .findAllByPosting_IdAndPosting_Company_Id(postingId, companyId);

        // 지원자가 없으면 빈 목록 반환
        if (applications.isEmpty()) {
            return List.of();
        }

        // 지원자들이 제출한 분석 ID 조회
        List<Long> analysisIds = applications.stream()
                .map(application -> application.getAnalysis().getId())
                .toList();

        // 분석 ID별 누락 요건 분류
        Map<Long, List<String>> missingRequirements = new LinkedHashMap<>();

        for (var row : requirementResultRepository.findMissingRequirements(analysisIds)) {
            missingRequirements
                    .computeIfAbsent(row.getAnalysisId(), id -> new ArrayList<>())
                    .add(row.getContent());
        }

        // 지원자별 분석 결과와 누락 요건 반환
        return applications.stream()
                .map(application -> {
                    ApplicationDetailResponse response = ApplicationDetailResponse.summary(application);

                    response.setNotFound(missingRequirements.getOrDefault(application.getAnalysis().getId(), List.of()));

                    return response;
                })
                .toList();
    }

    // 자사 지원서와 제출 당시 분석에 연결된 요건별 판정·근거를 조회
    @Transactional(readOnly = true)
    public ApplicationDetailResponse detail(LoginUser me, Long applicationId) {
        Long companyId = requireCompanyId(me);

        Application application = applicationRepository
                .findByIdAndPosting_Company_Id(applicationId, companyId)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));

        Long analysisId = application.getAnalysis().getId();
        var rows = requirementResultRepository.findReviewRowsByAnalysisId(analysisId);

        Map<Long, RequirementReview> results = new LinkedHashMap<>();
        for (var row : rows) {
            RequirementReview result = results.computeIfAbsent(
                    row.getResultId(),
                    id -> new RequirementReview(
                            row.getRequirementId(),
                            row.getRequirementContent(),
                            row.getVerdict(),
                            new ArrayList<>()));

            if (row.getEvidenceId() != null) {
                result.getEvidences().add(new EvidenceItem(
                        row.getEvidenceId(),
                        row.getSourceType(),
                        row.getEvidenceQuote()));
            }
        }

        ApplicationDetailResponse response = ApplicationDetailResponse.from(application);
        response.setRequirementResults(List.copyOf(results.values()));
        return response;
    }

    // 기업 담당자가 자사 공고에 접수된 지원서의 검토 상태를 변경
    @Transactional
    public void updateStatus(LoginUser me, Long applicationId, ApplicationStatusUpdateRequest request) {
        Long companyId = requireCompanyId(me);

        int updated = applicationRepository.updateReviewStatus(
                applicationId, companyId, request.getStatus().name());

        if (updated == 0) {
            throw new ProofException(
                    ErrorCode.NOT_FOUND,
                    ErrorCode.NOT_FOUND.getMessage(),
                    List.of());
        }
    }

    // 토큰의 기업 담당자 정보와 DB에 등록된 현재 소속 기업을 대조
    private Long requireCompanyId(LoginUser me) {
        if (me == null) {
            throw new ProofException(
                    ErrorCode.UNAUTHORIZED,
                    ErrorCode.UNAUTHORIZED.getMessage(),
                    List.of());
        }

        User user = userRepository.findById(me.userId())
                .orElseThrow(() -> new ProofException(
                        ErrorCode.UNAUTHORIZED,
                        ErrorCode.UNAUTHORIZED.getMessage(),
                        List.of()));

        Company company = user.getCompany();
        if (company == null || !me.isCompanyOf(company.getId())) {
            throw new ProofException(
                    ErrorCode.FORBIDDEN,
                    ErrorCode.FORBIDDEN.getMessage(),
                    List.of());
        }
        return company.getId();
    }
}