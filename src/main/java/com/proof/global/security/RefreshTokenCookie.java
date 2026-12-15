package com.proof.global.security;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

/**
 * Refresh Token 쿠키 — 일반 로그인과 소셜 로그인이 같은 설정을 쓴다
 * <p>HttpOnly: 자바스크립트가 못 읽음(XSS로 훔쳐 가지 못하게) · Secure: HTTPS로만(localhost는 예외로 허용)
 * · SameSite=Strict: 다른 사이트에서 보낸 요청에는 안 붙음
 */
public final class RefreshTokenCookie {

	/** 쿠키 이름 */
	public static final String NAME = "refreshToken";
	/** 쿠키를 보낼 주소 — 로그인 · 재발급 · 로그아웃에만 붙고 다른 API 요청에는 안 붙는다 */
	private static final String PATH = "/api/v1/auth";

	private RefreshTokenCookie() {
	}

	/** 새 Refresh Token을 담은 쿠키 */
	public static ResponseCookie of(String token, long validitySeconds) {
		return build(token, Duration.ofSeconds(validitySeconds));
	}

	/** 쿠키를 지우는 쿠키 (로그아웃) */
	public static ResponseCookie expired() {
		return build("", Duration.ZERO);
	}

	private static ResponseCookie build(String value, Duration maxAge) {
		return ResponseCookie.from(NAME, value)
				.httpOnly(true)
				.secure(true)
				.sameSite("Strict")
				.path(PATH)
				.maxAge(maxAge)
				.build();
	}
}
