package com.proof.report.dto;

import com.proof.report.entity.ReportStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 신고 처리 요청 (JSON)
 * <p>IN_PROGRESS · DONE만 받는 검사, "DONE이면 처리 내용 필수", "hideTarget은 공고 신고만" 검사는 서비스에서 한다.
 */
public record ReportHandleRequest(
		@NotNull ReportStatus status,              // IN_PROGRESS 또는 DONE
		@Size(max = 500) String handleNote,        // 처리 내용 (DONE일 때 필수)
		Boolean hideTarget) {                      // true면 공고를 비공개(HIDDEN)로 (선택)

	/** hideTarget을 안 보냈으면 false */
	public boolean hide() {
		return Boolean.TRUE.equals(hideTarget);
	}
}
