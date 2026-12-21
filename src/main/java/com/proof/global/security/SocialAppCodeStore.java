package com.proof.global.security;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * 앱 소셜 로그인용 1회용 코드 — 코드 → 회원 번호
 * <p>앱은 앱 안 브라우저(Custom Tab)로 소셜 로그인을 하는데, 그 브라우저의 쿠키는 앱이 읽을 수 없다.
 * 그래서 로그인이 끝나면 Refresh Token 쿠키 대신 이 코드를 앱 주소(proofapp://social?code=)로 넘기고,
 * 앱이 코드를 서버에 보내 토큰으로 바꾼다 ({@code POST /api/v1/auth/oauth2/app-token}).
 * <p>1분 안에 한 번만 쓸 수 있다. Refresh Token처럼 서버 메모리에 둔다 (서버를 다시 켜면 사라짐 — 1분짜리라 괜찮음).
 */
@Component
public class SocialAppCodeStore {

	static final Duration VALIDITY = Duration.ofMinutes(1);

	private final SecureRandom random = new SecureRandom();
	private final Map<String, Entry> codes = new ConcurrentHashMap<>();
	private final Clock clock;

	public SocialAppCodeStore() {
		this(Clock.systemUTC());
	}

	SocialAppCodeStore(Clock clock) {
		this.clock = clock;
	}

	/** 새 코드를 만들어 저장하고 돌려준다 (URL에 그대로 넣을 수 있는 글자만) */
	public String issue(Long userId) {
		removeExpired();
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		codes.put(code, new Entry(userId, clock.instant().plus(VALIDITY)));
		return code;
	}

	/** 코드를 꺼내면서 지운다 — 없거나 만료 · 이미 쓴 코드면 빈 값 */
	public Optional<Long> consume(String code) {
		if (code == null || code.isBlank()) {
			return Optional.empty();
		}
		Entry entry = codes.remove(code.trim());
		if (entry == null || entry.expiresAt().isBefore(clock.instant())) {
			return Optional.empty();
		}
		return Optional.of(entry.userId());
	}

	/** 쓰지 않고 만료된 코드 정리 (새 코드를 만들 때마다) */
	private void removeExpired() {
		Instant now = clock.instant();
		codes.values().removeIf(e -> e.expiresAt().isBefore(now));
	}

	private record Entry(Long userId, Instant expiresAt) {
	}
}
