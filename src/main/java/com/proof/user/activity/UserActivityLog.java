package com.proof.user.activity;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// table: user_activity_logs
/**
 * 회원 행동 로그 — 이탈 탐지 모델의 특징(최근성 · 빈도 · 추세 · 쉰 기간 · 활동량 · 다양성)을 계산하는 원본.
 * <p>회원이 탈퇴해도 로그는 남긴다 → users에 외래 키를 걸지 않고 번호만 둔다. 90일이 지나면 ActivityLogCleanupJob이 지운다.
 */
@Entity
@Table(name = "user_activity_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserActivityLog {

	/** 로그 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 회원 번호 (탈퇴해도 남김) */
	@Column(name = "user_id", nullable = false)
	private Long userId;

	/** 행동 종류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "action", nullable = false, length = 30)
	private ActivityType action;

	/** 대상 번호 (공고 · 자료, 없으면 비움) */
	@Column(name = "target_id")
	private Long targetId;

	/** 행동한 시각 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	public static UserActivityLog of(Long userId, ActivityType action, Long targetId) {
		UserActivityLog log = new UserActivityLog();
		log.userId = userId;
		log.action = action;
		log.targetId = targetId;
		return log;
	}
}
