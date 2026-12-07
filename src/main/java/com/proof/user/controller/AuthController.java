package com.proof.user.controller;

import java.time.Duration;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.RefreshTokenStore;
import com.proof.user.dto.AuthResult;
import com.proof.user.dto.LoginRequest;
import com.proof.user.dto.LoginResponse;
import com.proof.user.dto.SignUpRequest;
import com.proof.user.dto.SignUpResponse;
import com.proof.user.dto.TokenResponse;
import com.proof.user.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

	/** Refresh Token 쿠키 이름 */
	private static final String REFRESH_COOKIE = "refreshToken";
	/** 쿠키를 보낼 주소 — 재발급 · 로그아웃에만 붙고 다른 API 요청에는 안 붙는다 */
	private static final String REFRESH_COOKIE_PATH = "/api/v1/auth";

	private final AuthService authService;
	private final RefreshTokenStore refreshTokenStore;

	/** 개인 회원가입 */
	@PostMapping("/signup")
	@ResponseStatus(HttpStatus.CREATED)
	public ApiResponse<SignUpResponse> signUp(@Valid @RequestBody SignUpRequest request) {
		return ApiResponse.ok(authService.signUp(request));
	}

	/** 로그인 — Access Token은 본문, Refresh Token은 HttpOnly 쿠키 */
	@PostMapping("/login")
	public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
		return withRefreshCookie(authService.login(request));
	}

	/** 토큰 재발급 — 본문 없이 쿠키만. 새 Refresh Token으로 쿠키를 바꾼다 */
	@PostMapping("/refresh")
	public ResponseEntity<ApiResponse<TokenResponse>> refresh(
			@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
		return withRefreshCookie(authService.refresh(refreshToken));
	}

	/** 로그아웃 — Refresh Token을 지우고 쿠키를 만료시킨다 (로그인한 사람만, 보안 설정에서 검사) */
	@PostMapping("/logout")
	public ResponseEntity<Void> logout(
			@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
		authService.logout(refreshToken);
		return ResponseEntity.noContent()
				.header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
				.build();
	}

	/** 본문은 공통 응답으로, Refresh Token은 쿠키로 */
	private <T> ResponseEntity<ApiResponse<T>> withRefreshCookie(AuthResult<T> result) {
		ResponseCookie cookie = refreshCookie(result.refreshToken(),
				Duration.ofSeconds(refreshTokenStore.getValiditySeconds()));
		return ResponseEntity.ok()
				.header(HttpHeaders.SET_COOKIE, cookie.toString())
				.body(ApiResponse.ok(result.body()));
	}

	/**
	 * Refresh Token 쿠키
	 * <p>HttpOnly: 자바스크립트가 못 읽음(XSS로 훔쳐 가지 못하게) · Secure: HTTPS로만(localhost는 예외로 허용)
	 * · SameSite=Strict: 다른 사이트에서 보낸 요청에는 안 붙음
	 */
	private static ResponseCookie refreshCookie(String value, Duration maxAge) {
		return ResponseCookie.from(REFRESH_COOKIE, value)
				.httpOnly(true)
				.secure(true)
				.sameSite("Strict")
				.path(REFRESH_COOKIE_PATH)
				.maxAge(maxAge)
				.build();
	}
}
