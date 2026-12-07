package com.proof.global.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.proof.company.entity.ApprovalStatus;
import com.proof.company.repository.CompanyRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 승인 전 기업 차단 — 기업 API(/api/v1/company/**)는 회사가 승인(APPROVED)된 담당자만 쓸 수 있다.
 * <p>COMPANY 역할 검사는 SecurityConfig가 먼저 하고, 여기서는 회사 승인 여부만 본다.
 * <p>승인 상태는 토큰에 없으므로 요청마다 DB에서 확인한다 → 관리자가 승인하면 다시 로그인하지 않아도 바로 반영된다.
 * <p>적용 주소는 WebMvcConfig에서 등록한다.
 */
@Component
@RequiredArgsConstructor
public class CompanyApprovalInterceptor implements HandlerInterceptor {

	private final CompanyRepository companyRepository;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		// 1. 로그인 정보 꺼내기 — JwtAuthenticationFilter가 principal에 넣어 둔 LoginUser
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !(auth.getPrincipal() instanceof LoginUser me)) {
			throw new ProofException(ErrorCode.UNAUTHORIZED);
		}

		// 2. 회사 승인 확인 — 소속 회사가 없거나 APPROVED가 아니면(PENDING · REJECTED) 403
		Long companyId = me.companyId();
		if (companyId == null
				|| !companyRepository.existsByIdAndApprovalStatus(companyId, ApprovalStatus.APPROVED)) {
			throw new ProofException(ErrorCode.COMPANY_NOT_APPROVED);
		}

		// 3. 통과 → Controller로
		return true;
	}
}
