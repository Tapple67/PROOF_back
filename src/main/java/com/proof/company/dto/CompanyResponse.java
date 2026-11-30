package com.proof.company.dto;

import java.time.LocalDateTime;

import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;
import com.proof.user.entity.CompanyRole;
import com.proof.user.entity.User;

/**
 * 기업 응답 — ADM-03 기업 가입 신청 목록의 한 줄
 * <p>applicant는 그 기업의 첫 담당자(가장 먼저 가입한 users). 담당자가 없으면 null
 */
public record CompanyResponse(
		Long companyId,
		String name,
		String businessRegNo,
		String industry,
		Applicant applicant,
		ApprovalStatus approvalStatus,
		LocalDateTime createdAt,
		String reviewNote,
		LocalDateTime reviewedAt) {

	public static CompanyResponse of(Company c, User applicant) {
		return new CompanyResponse(c.getId(), c.getName(), c.getBusinessRegNo(), c.getIndustry(),
				applicant == null ? null : Applicant.from(applicant),
				c.getApprovalStatus(), c.getCreatedAt(), c.getReviewNote(), c.getReviewedAt());
	}

	/** 신청한 담당자 */
	public record Applicant(Long userId, String name, String email, CompanyRole companyRole) {

		static Applicant from(User u) {
			return new Applicant(u.getId(), u.getName(), u.getEmail(), u.getCompanyRole());
		}
	}
}
