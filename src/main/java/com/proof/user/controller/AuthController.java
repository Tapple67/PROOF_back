package com.proof.user.controller;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.RefreshTokenCookie;
import com.proof.global.security.RefreshTokenStore;
import com.proof.user.dto.AuthResult;
import com.proof.user.dto.EmailCodeSendRequest;
import com.proof.user.dto.EmailCodeVerifyRequest;
import com.proof.user.dto.LoginRequest;
import com.proof.user.dto.LoginResponse;
import com.proof.user.dto.SignUpRequest;
import com.proof.user.dto.SignUpResponse;
import com.proof.user.dto.TokenResponse;
import com.proof.user.service.AuthService;
import com.proof.user.service.EmailVerificationService;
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

	private final AuthService authService;
	private final RefreshTokenStore refreshTokenStore;
	private final EmailVerificationService emailVerificationService;

	/** 가입 인증번호 보내기 — 이미 가입된 이메일 409, 1분 안에 다시 요청 429 */
	@PostMapping("/email/code")
	public ResponseEntity<Void> sendEmailCode(@Valid @RequestBody EmailCodeSendRequest request) {
		emailVerificationService.sendCode(request.email());
		return ResponseEntity.noContent().build();
	}

	/** 가입 인증번호 확인 — 맞으면 30분 안에 가입할 수 있다 */
	@PostMapping("/email/verify")
	public ResponseEntity<Void> verifyEmailCode(@Valid @RequestBody EmailCodeVerifyRequest request) {
		emailVerificationService.verify(request.email(), request.code());
		return ResponseEntity.noContent().build();
	}

	/** 개인 회원가입 — 이메일 인증을 마친 뒤에만 */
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
			@CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
		return withRefreshCookie(authService.refresh(refreshToken));
	}

	/** 로그아웃 — Refresh Token을 지우고 쿠키를 만료시킨다 (로그인한 사람만, 보안 설정에서 검사) */
	@PostMapping("/logout")
	public ResponseEntity<Void> logout(
			@CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
		authService.logout(refreshToken);
		return ResponseEntity.noContent()
				.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.expired().toString())
				.build();
	}

	/** 본문은 공통 응답으로, Refresh Token은 쿠키로 */
	private <T> ResponseEntity<ApiResponse<T>> withRefreshCookie(AuthResult<T> result) {
		ResponseCookie cookie = RefreshTokenCookie.of(result.refreshToken(),
				refreshTokenStore.getValiditySeconds());
		return ResponseEntity.ok()
				.header(HttpHeaders.SET_COOKIE, cookie.toString())
				.body(ApiResponse.ok(result.body()));
	}
}
