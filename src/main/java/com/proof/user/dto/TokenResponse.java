package com.proof.user.dto;

/**
 * 토큰 재발급 응답 — 새 Access Token (Refresh Token은 쿠키로)
 */
public record TokenResponse(String accessToken, long expiresIn) {
}
