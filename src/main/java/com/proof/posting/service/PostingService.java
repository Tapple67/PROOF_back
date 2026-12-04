package com.proof.posting.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proof.company.entity.Company;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.repository.PostingRepository;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class PostingService {
    private final PostingRepository postingRepository;
    private final UserRepository userRepository;

    @Transactional
    public Long create(LoginUser me, PostingCreateRequest request) {
        // 로그인한 회원을 조회하고 현재 소속 기업을 확인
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
        // 최초 등록 화면에서 허용하는 상태인지 확인한 뒤 공고를 저장
        PostingStatus status = request.getStatus();
        if (status != PostingStatus.DRAFT && status != PostingStatus.OPEN) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED,
                    ErrorCode.VALIDATION_FAILED.getMessage(),
                    List.of(new ApiResponse.FieldErrorDetail(
                            "status", "DRAFT 또는 OPEN을 입력해 주세요.")));
        }
        return postingRepository.insertManual(company, request);
    }
}
