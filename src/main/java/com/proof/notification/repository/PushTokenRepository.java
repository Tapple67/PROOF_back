package com.proof.notification.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.notification.entity.PushToken;

// table: push_tokens
public interface PushTokenRepository extends JpaRepository<PushToken, Long> {

	/** 토큰으로 찾기 (UNIQUE uk_push_tokens_token) */
	Optional<PushToken> findByToken(String token);
}
