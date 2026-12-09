package com.proof.report.dto;

import com.proof.report.entity.Report;
import com.proof.report.entity.ReportStatus;
import java.time.LocalDateTime;

/**
 * 신고 처리 결과 — 관리자 화면이 목록의 그 줄을 갱신할 때 쓴다
 *
 * @param targetHidden 이번 처리로 공고를 비공개로 돌렸는지
 */
public record ReportHandleResponse(
		Long reportId, ReportStatus status, String handleNote, LocalDateTime handledAt, boolean targetHidden) {

	// entity -> dto
	public static ReportHandleResponse of(Report report, boolean targetHidden) {
		return new ReportHandleResponse(report.getId(), report.getStatus(), report.getHandleNote(),
				report.getHandledAt(), targetHidden);
	}
}
