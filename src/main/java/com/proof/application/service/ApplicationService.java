package com.proof.application.service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final RequirementResultRepository requirementResultRepository;

    // 지원자가 선택한 분석 ID로 지원서를 제출
    @Transactional
    public Long submit(LoginUser me, Long postingId, ApplicationSubmitRequest request) {
        if (me == null) {
            throw new ProofException(
                    ErrorCode.UNAUTHORIZED,
                    ErrorCode.UNAUTHORIZED.getMessage(),
                    List.of());
        }

        int inserted;
        try {
            inserted = applicationRepository.insertSubmission(
                    postingId, me.userId(), request.getAnalysisId());
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql
                    && "23505".equals(sql.getSQLState())) { // PostgreSQL UNIQUE 위반 (MySQL은 오류 번호 1062였음)
                throw new ProofException(
                        ErrorCode.CONFLICT,
                        "이미 지원한 공고입니다.",
                        List.of());
            }
            throw ex;
        }

        if (inserted == 0) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getMessage(),
                    List.of(new ApiResponse.FieldErrorDetail(
                            "analysisId", "본인이 해당 공고에 대해 수행한 분석을 선택해 주세요.")));
        }
        return applicationRepository.findLastInsertedId();
    }

    // 자사 공고인지 확인한 뒤 해당 공고의 지원서 목록을 반환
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
        return applicationRepository
                .findAllByPosting_IdAndPosting_Company_Id(postingId, companyId)
                .stream()
                .map(ApplicationDetailResponse::summary)
                .toList();
    }

    // 자사 지원서의 상세 정보와 제출 당시 분석의 요건별 근거를 반환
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

        // 판정 ID를 기준으로 묶어 한 요건에 속한 근거들을 함께 담는다.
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

    // 로그인 회원의 현재 소속 기업과 토큰의 기업 담당자 정보를 확인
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

    @Transactional
    public void updateStatus(
        LoginUser me, Long applicationId, ApplicationStatusUpdateRequest request) {

    Long companyId = requireCompanyId(me);

    int updated = applicationRepository.updateReviewStatus(
            applicationId,
            companyId,
            request.getStatus().name());

        // 같은 상태를 다시 요청하면 변경 건수가 0일 수 있어 자사 지원서의 존재를 확인
        if (updated == 0 && applicationRepository
                .findByIdAndPosting_Company_Id(applicationId, companyId).isEmpty()) {
            throw new ProofException(
                    ErrorCode.NOT_FOUND,
                    ErrorCode.NOT_FOUND.getMessage(),
                    List.of());
        }
    }
}
