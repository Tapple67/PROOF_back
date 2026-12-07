package com.proof.global.security;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Refresh Token을 서버 메모리에 저장한다 (1차).
 * <p>서버를 다시 켜면 모두 사라진다 → 다시 로그인. 서버가 여러 대면 공유되지 않으므로 그때는 Redis로 바꾼다.
 * <p>토큰은 JWT가 아니라 의미 없는 랜덤 문자열이다. 서버가 저장해 둔 것만 유효하다.
 */
@Component
public class InMemoryRefreshTokenStore implements RefreshTokenStore {

	private static final SecureRandom RANDOM = new SecureRandom();

	/** 요청이 동시에 와도 안전한 Map */
	private final Map<String, Entry> tokens = new ConcurrentHashMap<>();
	private final long validitySeconds;

	public InMemoryRefreshTokenStore(@Value("${jwt.refresh-token-validity-seconds}") long validitySeconds) {
		this.validitySeconds = validitySeconds;
	}

	@Override
	public String issue(Long userId) {
		removeExpired();
		// 32바이트 랜덤 → URL · 쿠키에 안전한 글자(base64url, = 없음)
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		tokens.put(token, new Entry(userId, Instant.now().plusSeconds(validitySeconds)));
		return token;
	}

	@Override
	public Optional<Long> consume(String token) {
		if (token == null) {
			return Optional.empty();
		}
		// remove는 꺼내면서 지우는 한 동작 → 같은 토큰으로 동시에 재발급해도 한 번만 성공
		Entry entry = tokens.remove(token);
		if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
			return Optional.empty();
		}
		return Optional.of(entry.userId());
	}

	@Override
	public void delete(String token) {
		if (token != null) {
			tokens.remove(token);
		}
	}

	@Override
	public long getValiditySeconds() {
		return validitySeconds;
	}

	/** 만료된 토큰 정리 — 로그아웃 없이 떠난 토큰이 계속 쌓이지 않게 발급할 때마다 */
	private void removeExpired() {
		Instant now = Instant.now();
		tokens.values().removeIf(e -> e.expiresAt().isBefore(now));
	}

	private record Entry(Long userId, Instant expiresAt) {
	}
}
