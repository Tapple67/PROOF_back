package com.proof.application.service;

import java.sql.SQLException;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proof.application.dto.ApplicationSubmitRequest;
import com.proof.application.repository.ApplicationRepository;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class ApplicationService {
    private final ApplicationRepository applicationRepository;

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
}
