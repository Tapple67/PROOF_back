package com.proof.recommendation.entity;

import com.proof.user.entity.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: recommendations
/**
 * 공고 추천 — 경험 공간 기준 공고 추천 1회. 후보 공고마다 분석을 만들어 매칭률 높은 순으로 보여줌 (P07~P09, M01)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "recommendations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Recommendation {

	/** 추천 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 요청 회원 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	/** 진행 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 20)
	private RecommendStatus status = RecommendStatus.SEARCHING;

	/** 찾은 후보 공고 수 (P09 '추천 공고 · 5개') */
	@Column(name = "candidate_count")
	private Integer candidateCount;

	/** 요청 일시 ('다시 찾기'마다 새 행) */
	@CreationTimestamp
	@Column(name = "requested_at", nullable = false, updatable = false)
	private LocalDateTime requestedAt;

	/** 완료 일시 */
	@Column(name = "finished_at")
	private LocalDateTime finishedAt;
}
