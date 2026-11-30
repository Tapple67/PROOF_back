package com.proof.user.dto;

import java.time.LocalDateTime;

import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;
import com.proof.user.entity.CompanyRole;
import com.proof.user.entity.User;
import com.proof.user.entity.UserRole;

/**
 * 회원 응답 — AUTH-07 내 정보 조회
 * <p>companyRole · company는 기업 담당자만 값이 있고, 다른 역할은 null
 */
public record UserResponse(
		Long userId,
		String email,
		String name,
		UserRole role,
		CompanyRole companyRole,
		CompanyInfo company) {

	public static UserResponse from(User user) {
		Company c = user.getCompany();
		return new UserResponse(user.getId(), user.getEmail(), user.getName(), user.getRole(),
				user.getCompanyRole(), c == null ? null : CompanyInfo.from(c));
	}

	/** 소속 기업과 승인 상태 (반려 사유 포함) */
	public record CompanyInfo(
			Long companyId,
			String name,
			String industry,
			ApprovalStatus approvalStatus,
			String reviewNote,
			LocalDateTime reviewedAt) {

		static CompanyInfo from(Company c) {
			return new CompanyInfo(c.getId(), c.getName(), c.getIndustry(), c.getApprovalStatus(),
					c.getReviewNote(), c.getReviewedAt());
		}
	}
}
