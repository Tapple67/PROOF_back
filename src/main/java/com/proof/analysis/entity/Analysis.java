package com.proof.analysis.entity;

import com.proof.posting.entity.Posting;
import com.proof.recommendation.entity.Recommendation;
import com.proof.user.entity.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: analyses
/**
 * 분석 — 공고 1개 × 고른 자료 버전 분석 1회 (공고 추천이 만든 분석 포함). 작업 큐 상태·단계·재시도와 매칭률 저장 (P10, A06)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "analyses")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Analysis {

	/** 분석 ID = 작업 번호 (#2341) */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 요청 회원 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	/** 대상 공고 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "posting_id", nullable = false)
	private Posting posting;

	/** 분석에 쓴 공고 버전 (requirements.posting_version) */
	@Column(name = "posting_version", nullable = false)
	private Integer postingVersion;

	/** 공고 추천에서 만들어진 분석이면 그 추천 (직접 요청한 분석은 NULL) */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "recommendation_id")
	private Recommendation recommendation;

	/** 이번 공고와 비교한 자료 버전 id 목록 (예: [12, 15, 21]). 분석 당시 버전을 고정 (P03 '이번 공고와 비교할 자료') */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "version_ids", nullable = false, columnDefinition = "jsonb")
	private List<Long> versionIds = new ArrayList<>();

	/** 작업 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 20)
	private AnalysisStatus status = AnalysisStatus.QUEUED;

	/** 진행 단계 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "current_step", nullable = false, length = 20)
	private AnalysisStep currentStep = AnalysisStep.QUEUE;

	/** 시도 횟수 (최대 3번 재시도) */
	@Column(name = "attempt_count", nullable = false)
	private Integer attemptCount = 0;

	/** 실패 사유 (예: LLM 응답 시간 초과) */
	@Column(name = "error_message", length = 500)
	private String errorMessage;

	/** 충족 요건 수 */
	@Column(name = "matched_count")
	private Integer matchedCount;

	/** 평가 대상 요건 수 */
	@Column(name = "evaluated_count")
	private Integer evaluatedCount;

	/** 매칭률(%) = 충족 ÷ 평가 대상 × 100. NULL = 산정 대기 */
	@Column(name = "match_rate", precision = 5, scale = 2)
	private BigDecimal matchRate;

	/** 접수 일시 (대기 순서 기준) */
	@CreationTimestamp
	@Column(name = "requested_at", nullable = false, updatable = false)
	private LocalDateTime requestedAt;

	/** 완료 일시 (처리 시간 측정) */
	@Column(name = "finished_at")
	private LocalDateTime finishedAt;
}
