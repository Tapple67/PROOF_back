package com.proof.global.security;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.proof.global.store.TempStore;

/**
 * Refresh Token을 {@link TempStore}에 저장한다 — 키 {@code rt:{토큰}} → 회원 번호, 유효 시간 = 쿠키 Max-Age.
 * <p>Redis로 켜면 서버를 다시 켜도 로그인이 유지된다. 메모리로 켜면 예전처럼 재시작 때 사라진다.
 * <p>토큰은 JWT가 아니라 의미 없는 랜덤 문자열이다. 서버가 저장해 둔 것만 유효하다.
 */
@Component
public class TempStoreRefreshTokenStore implements RefreshTokenStore {

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final String KEY = "rt:";

	private final TempStore store;
	private final long validitySeconds;

	public TempStoreRefreshTokenStore(TempStore store,
			@Value("${jwt.refresh-token-validity-seconds}") long validitySeconds) {
		this.store = store;
		this.validitySeconds = validitySeconds;
	}

	@Override
	public String issue(Long userId) {
		// 32바이트 랜덤 → URL · 쿠키에 안전한 글자(base64url, = 없음)
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		store.set(KEY + token, userId.toString(), Duration.ofSeconds(validitySeconds));
		return token;
	}

	@Override
	public Optional<Long> consume(String token) {
		if (token == null || token.isBlank()) {
			return Optional.empty();
		}
		// 꺼내면서 지우기 (GETDEL) → 같은 토큰으로 동시에 재발급해도 한 번만 성공
		return store.getAndDelete(KEY + token).map(Long::valueOf);
	}

	@Override
	public void delete(String token) {
		if (token != null && !token.isBlank()) {
			store.delete(KEY + token);
		}
	}

	@Override
	public long getValiditySeconds() {
		return validitySeconds;
	}
}
