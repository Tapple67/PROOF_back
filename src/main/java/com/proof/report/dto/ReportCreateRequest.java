package com.proof.report.dto;

import com.proof.report.entity.ReportTarget;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 신고 접수 요청 (JSON)
 * <p>대상이 있는지 · 본인 분석인지 · 중복 신고인지는 서비스에서 검사한다.
 */
public record ReportCreateRequest(
		@NotNull ReportTarget targetType,          // POSTING 또는 ANALYSIS
		@NotNull @Positive Long targetId,          // postings.id 또는 analyses.id
		@NotBlank @Size(max = 100) String reason,  // 사유 (예: 마감일 오기재)
		@Size(max = 1000) String memo) {           // 신고자 메모 (선택)
}
