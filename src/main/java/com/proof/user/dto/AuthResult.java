package com.proof.user.dto;

/**
 * Service → Controller 전달용 — 응답 본문과, 쿠키에 담을 Refresh Token
 * <p>Refresh Token은 본문에 넣지 않고 Controller가 HttpOnly 쿠키로 보낸다.
 */
public record AuthResult<T>(T body, String refreshToken) {
}
