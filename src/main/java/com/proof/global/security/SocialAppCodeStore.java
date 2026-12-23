package com.proof.global.security;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.proof.global.store.MemoryTempStore;
import com.proof.global.store.TempStore;

/**
 * 앱 소셜 로그인용 1회용 코드 — 코드 → 회원 번호
 * <p>앱은 앱 안 브라우저(Custom Tab)로 소셜 로그인을 하는데, 그 브라우저의 쿠키는 앱이 읽을 수 없다.
 * 그래서 로그인이 끝나면 Refresh Token 쿠키 대신 이 코드를 앱 주소(proofapp://social?code=)로 넘기고,
 * 앱이 코드를 서버에 보내 토큰으로 바꾼다 ({@code POST /api/v1/auth/oauth2/app-token}).
 * <p>1분 안에 한 번만 쓸 수 있다. {@link TempStore}에 키 {@code appcode:{코드}}로 둔다 (만료는 저장소가 처리).
 */
@Component
public class SocialAppCodeStore {

	static final Duration VALIDITY = Duration.ofMinutes(1);
	private static final String KEY = "appcode:";

	private final SecureRandom random = new SecureRandom();
	private final TempStore store;

	@Autowired
	public SocialAppCodeStore(TempStore store) {
		this.store = store;
	}

	/** 테스트에서 시간을 움직이려고 Clock을 받는다 (메모리 저장소) */
	SocialAppCodeStore(Clock clock) {
		this(new MemoryTempStore(clock));
	}

	/** 새 코드를 만들어 저장하고 돌려준다 (URL에 그대로 넣을 수 있는 글자만) */
	public String issue(Long userId) {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		store.set(KEY + code, userId.toString(), VALIDITY);
		return code;
	}

	/** 코드를 꺼내면서 지운다 — 없거나 만료 · 이미 쓴 코드면 빈 값 */
	public Optional<Long> consume(String code) {
		if (code == null || code.isBlank()) {
			return Optional.empty();
		}
		return store.getAndDelete(KEY + code.trim()).map(Long::valueOf);
	}
}
