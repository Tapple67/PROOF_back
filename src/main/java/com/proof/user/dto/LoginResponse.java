package com.proof.user.dto;

import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;
import com.proof.user.entity.User;
import com.proof.user.entity.UserRole;

public record LoginResponse(String accessToken, long expiresIn, LoginUserInfo user) {

	public static LoginResponse of(String accessToken, long expiresIn, User user) {
		return new LoginResponse(accessToken, expiresIn, LoginUserInfo.from(user));
	}

	/** 로그인한 회원 */
	public record LoginUserInfo(Long userId, String name, UserRole role, Long companyId, CompanyStatus company) {

		static LoginUserInfo from(User user) {
			Company c = user.getCompany();
			return new LoginUserInfo(user.getId(), user.getName(), user.getRole(),
					c == null ? null : c.getId(),
					c == null ? null : CompanyStatus.from(c));
		}
	}

	/** 기업 담당자만 — 소속 기업과 승인 상태 */
	public record CompanyStatus(String name, ApprovalStatus approvalStatus, String reviewNote) {

		static CompanyStatus from(Company c) {
			return new CompanyStatus(c.getName(), c.getApprovalStatus(), c.getReviewNote());
		}
	}
}