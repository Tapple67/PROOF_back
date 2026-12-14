package com.proof.user.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: social_accounts
/**
 * 소셜 계정 연결 — 어느 제공자의 누구가 우리 회원 누구인지
 */
@Entity
@Table(name = "social_accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SocialAccount {

	/** 소셜 계정 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 연결된 회원 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	/** 제공자 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "provider", nullable = false, length = 20)
	private SocialProvider provider;

	/** 제공자가 준 고유 번호 (구글은 sub) */
	@Column(name = "provider_user_id", nullable = false, length = 255)
	private String providerUserId;

	/** 연결 일시 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	public static SocialAccount create(User user, SocialProvider provider, String providerUserId) {
		SocialAccount account = new SocialAccount();
		account.user = user;
		account.provider = provider;
		account.providerUserId = providerUserId;
		return account;
	}
}
