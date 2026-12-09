package com.proof.report.entity;

import com.proof.user.entity.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: reports
/**
 * 신고 — 공고·분석 결과 신고와 관리자 처리 (A03)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "reports")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Report {

	/** 신고 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 신고자 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "reporter_id", nullable = false)
	private User reporter;

	/** 신고 대상 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "target_type", nullable = false, length = 20)
	private ReportTarget targetType;

	/** 대상 ID (postings.id 또는 analyses.id) */
	@Column(name = "target_id", nullable = false)
	private Long targetId;

	/** 사유 (예: 허위 조건 의심, 근거 출처 오류, 마감일 오기재) */
	@Column(name = "reason", nullable = false, length = 100)
	private String reason;

	/** 신고자 메모 */
	@Column(name = "memo", columnDefinition = "TEXT")
	private String memo;

	/** 처리 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 20)
	private ReportStatus status = ReportStatus.RECEIVED;

	/** 처리 내용 (예: 기업에 확인 요청 후 공고 비공개) */
	@Column(name = "handle_note", length = 500)
	private String handleNote;

	/** 처리 일시 */
	@Column(name = "handled_at")
	private LocalDateTime handledAt;

	/** 접수 일시 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	/** 신고 접수 — 상태는 RECEIVED로 시작한다 */
	public static Report create(User reporter, ReportTarget targetType, Long targetId, String reason, String memo) {
		Report report = new Report();
		report.reporter = reporter;
		report.targetType = targetType;
		report.targetId = targetId;
		report.reason = reason;
		report.memo = memo;
		return report;
	}

	/** 처리 완료됐는지 — 완료된 신고는 다시 바꾸지 않는다 */
	public boolean isDone() {
		return status == ReportStatus.DONE;
	}

	/** 관리자 처리 — DONE으로 바꿀 때만 처리 일시를 남긴다 */
	public void handle(ReportStatus status, String handleNote) {
		this.status = status;
		this.handleNote = handleNote;
		if (status == ReportStatus.DONE) {
			this.handledAt = LocalDateTime.now();
		}
	}
}
