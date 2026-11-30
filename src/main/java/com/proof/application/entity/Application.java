package com.proof.application.entity;

import com.proof.analysis.entity.Analysis;
import com.proof.posting.entity.Posting;
import com.proof.user.entity.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: applications
/**
 * 지원 내역 — 지원 시 공고 버전·자료 버전·분석 결과를 고정한 제출본과 검토 상태 (P14, P15, C04, C05, A05)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "applications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Application {

	/** 지원 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 지원 공고 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "posting_id", nullable = false)
	private Posting posting;

	/** 지원자 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	/** 제출한 분석 = 고정된 공고 버전·자료 버전·근거·매칭률 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "analysis_id", nullable = false)
	private Analysis analysis;

	/** 검토 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 20)
	private ApplicationStatus status = ApplicationStatus.SUBMITTED;

	/** 제출 일시 */
	@CreationTimestamp
	@Column(name = "submitted_at", nullable = false, updatable = false)
	private LocalDateTime submittedAt;
}
