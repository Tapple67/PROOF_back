package com.proof.notification.entity;

import com.proof.user.entity.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

// table: push_tokens
/**
 * 푸시 토큰 — [2차] Flutter 앱 FCM 기기 토큰 — 관심 공고 마감 D-3 푸시
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "push_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PushToken {

	/** 토큰 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 회원 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	/** FCM 기기 토큰 */
	@Column(name = "token", nullable = false, length = 255)
	private String token;

	/** 기기 종류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "platform", nullable = false, length = 20)
	private PushPlatform platform;

	/** 마지막 갱신 (만료 토큰 정리) */
	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	/** 새 기기 토큰 등록 */
	public static PushToken create(User user, String token, PushPlatform platform) {
		PushToken pushToken = new PushToken();
		pushToken.user = user;
		pushToken.token = token;
		pushToken.platform = platform;
		return pushToken;
	}

	/** 이 토큰의 주인인지 */
	public boolean isOwnedBy(Long userId) {
		return user.getId().equals(userId);
	}

	/**
	 * 이미 있는 토큰을 다시 등록 — 한 기기에서 다른 계정으로 로그인했으면 회원을 바꾼다.
	 * <p>값이 그대로여도 갱신 시각은 바뀌어야 하므로 updatedAt을 직접 넣는다
	 * (@UpdateTimestamp는 바뀐 값이 있어 UPDATE가 나갈 때만 채워진다).
	 */
	public void refresh(User user, PushPlatform platform) {
		this.user = user;
		this.platform = platform;
		this.updatedAt = LocalDateTime.now();
	}
}
