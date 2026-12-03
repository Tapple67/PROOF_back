package com.proof.company.dto;

import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;
import com.proof.user.entity.User;

/**
 * 기업 회원가입 응답 — 가입한 담당자와 회사, 승인 상태(가입 직후는 PENDING)
 */
public record CompanyRegisterResponse(
		Long userId, String email, String name,
		Long companyId, String companyName, ApprovalStatus approvalStatus) {

	// entity -> dto (User 안에 소속 Company가 들어 있다)
	public static CompanyRegisterResponse from(User user) {
		Company company = user.getCompany();
		return new CompanyRegisterResponse(
				user.getId(), user.getEmail(), user.getName(),
				company.getId(), company.getName(), company.getApprovalStatus());
	}
}
