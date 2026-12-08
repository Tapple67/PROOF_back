package com.proof.report.dto;

import com.proof.report.entity.Report;
import com.proof.report.entity.ReportStatus;
import java.time.LocalDateTime;

/**
 * 신고 접수 결과 — 화면은 "신고가 접수되었습니다"만 보여 주면 된다
 */
public record ReportCreateResponse(Long reportId, ReportStatus status, LocalDateTime createdAt) {

	// entity -> dto
	public static ReportCreateResponse from(Report report) {
		return new ReportCreateResponse(report.getId(), report.getStatus(), report.getCreatedAt());
	}
}
