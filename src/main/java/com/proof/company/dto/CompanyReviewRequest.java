package com.proof.company.dto;

import com.proof.company.entity.ApprovalStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 기업 승인·반려 요청 (JSON)
 * <p>APPROVED · REJECTED만 받는 검사와 "반려면 사유 필수" 검사는 서비스에서 한다.
 */
public record CompanyReviewRequest(
		@NotNull ApprovalStatus approvalStatus,   // APPROVED 또는 REJECTED
		@Size(max = 500) String reviewNote) {     // 반려 사유 (반려일 때만 필수)
}
