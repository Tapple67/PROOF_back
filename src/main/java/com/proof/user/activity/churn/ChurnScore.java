package com.proof.user.activity.churn;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// table: churn_scores
/**
 * 이탈 위험 점수 — 하루 한 번 채점한 결과. 같은 날 다시 채점하면 덮어쓴다 (보낸 푸시 기록은 그대로).
 * <p>행동 로그처럼 users 외래 키 없이 번호만 둔다. 90일이 지나면 채점할 때 같이 지운다.
 */
@Entity
@Table(name = "churn_scores")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChurnScore {

	/** 점수 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 회원 번호 */
	@Column(name = "user_id", nullable = false)
	private Long userId;

	/** 채점한 날 (한국 날짜) */
	@Column(name = "scored_on", nullable = false)
	private LocalDate scoredOn;

	/** 이탈 위험 점수 0~1 (순서용) */
	@Column(name = "score", nullable = false)
	private double score;

	/** 그날 위험 순위 0~1 (1이 가장 위험) */
	@Column(name = "risk_rank", nullable = false)
	private double riskRank;

	/** 이유 최대 2개, ", "로 이음 */
	@Column(name = "reasons", length = 200)
	private String reasons;

	/** 특징 6개 값 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "features", nullable = false, columnDefinition = "jsonb")
	private Map<String, Double> features;

	/** 모델 버전 */
	@Column(name = "model_version", nullable = false, length = 20)
	private String modelVersion;

	/** 이탈 방지 푸시를 보낸 시각 */
	@Column(name = "pushed_at")
	private LocalDateTime pushedAt;

	/** 처음 채점한 시각 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	public static ChurnScore of(Long userId, LocalDate scoredOn) {
		ChurnScore s = new ChurnScore();
		s.userId = userId;
		s.scoredOn = scoredOn;
		return s;
	}

	public void update(ChurnModel.Result result, String modelVersion) {
		this.score = result.score();
		this.riskRank = result.riskRank();
		this.reasons = result.reasons().isEmpty() ? null : String.join(", ", result.reasons());
		this.features = result.features();
		this.modelVersion = modelVersion;
	}

	public void markPushed(LocalDateTime at) {
		this.pushedAt = at;
	}
}
