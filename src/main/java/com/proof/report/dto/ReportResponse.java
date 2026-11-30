package com.proof.report.dto;

import java.time.LocalDateTime;

import com.proof.report.entity.Report;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;
import com.proof.user.entity.User;

/**
 * 신고 응답 — ADM-06 신고 목록의 한 줄
 * <p>targetTitle: 공고면 "회사명 · 공고명", 분석 결과면 "회원 이름 · 공고명", 대상이 지워졌으면 null
 */
public record ReportResponse(
		Long reportId,
		ReportTarget targetType,
		Long targetId,
		String targetTitle,
		String reason,
		String memo,
		Reporter reporter,
		ReportStatus status,
		LocalDateTime createdAt,
		String handleNote,
		LocalDateTime handledAt) {

	public static ReportResponse of(Report r, String targetTitle) {
		return new ReportResponse(r.getId(), r.getTargetType(), r.getTargetId(), targetTitle,
				r.getReason(), r.getMemo(), Reporter.from(r.getReporter()), r.getStatus(), r.getCreatedAt(),
				r.getHandleNote(), r.getHandledAt());
	}

	/** 신고자 */
	public record Reporter(Long userId, String name) {

		static Reporter from(User u) {
			return new Reporter(u.getId(), u.getName());
		}
	}
}
