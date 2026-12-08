package com.proof.application.service;

import java.sql.SQLException;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proof.application.dto.ApplicationDetailResponse;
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

    @Transactional
    public Long submit(LoginUser me, Long postingId, ApplicationSubmitRequest request) {
        if (me == null) {
            throw new ProofException(
                    ErrorCode.UNAUTHORIZED,
                    ErrorCode.UNAUTHORIZED.getMessage(),
                    List.of());
        }

        // 분석을 확인해 제출하고 DB의 중복 지원 오류를 반환
        int inserted;
        try {
            inserted = applicationRepository.insertSubmission(
                    postingId, me.userId(), request.getAnalysisId());
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause() instanceof SQLException sql
                    && sql.getErrorCode() == 1062) {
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

    // 지원서 ID를 직접 요청해도 자사 공고에 접수된 지원서만 조회
    @Transactional(readOnly = true)
    public ApplicationDetailResponse detail(LoginUser me, Long applicationId) {
        Long companyId = requireCompanyId(me);

        Application application = applicationRepository
                .findByIdAndPosting_Company_Id(applicationId, companyId)
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND,
                        ErrorCode.NOT_FOUND.getMessage(),
                        List.of()));
        return ApplicationDetailResponse.from(application);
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
}
