package com.proof.company.dto;

import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;
import java.time.LocalDateTime;

/**
 * 기업 승인·반려 결과 — 관리자 화면이 목록의 그 줄을 갱신할 때 쓴다
 */
public record CompanyReviewResponse(
		Long companyId, ApprovalStatus approvalStatus, String reviewNote, LocalDateTime reviewedAt) {

	// entity -> dto
	public static CompanyReviewResponse from(Company company) {
		return new CompanyReviewResponse(company.getId(), company.getApprovalStatus(),
				company.getReviewNote(), company.getReviewedAt());
	}
}
