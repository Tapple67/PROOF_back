package com.proof.global.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.user.dto.SocialProfile;
import com.proof.user.service.SocialLoginService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;

/**
 * 소셜 로그인이 끝난 뒤 — 성공하면 Refresh Token 쿠키를 주고 프론트로, 실패하면 이유와 함께 로그인 화면으로 보낸다.
 * <p>브라우저가 주소를 이동하는 중이라 JSON으로 응답하지 않는다. Access Token도 주소에 남기지 않고,
 * 프론트가 쿠키로 재발급받아 간다.
 */
@Slf4j
@Component
public class SocialLoginHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

	private final SocialLoginService socialLoginService;
	private final RefreshTokenStore refreshTokenStore;
	private final String frontendUrl;

	public SocialLoginHandler(SocialLoginService socialLoginService, RefreshTokenStore refreshTokenStore,
			@Value("${app.frontend-url}") String frontendUrl) {
		this.socialLoginService = socialLoginService;
		this.refreshTokenStore = refreshTokenStore;
		this.frontendUrl = frontendUrl;
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws IOException {
		endSession(request);
		try {
			// 1. 제공자가 준 정보를 우리 형식으로
			OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
			SocialProfile profile = SocialProfile.of(
					token.getAuthorizedClientRegistrationId(), token.getPrincipal().getAttributes());

			// 2. 회원 찾기 · 가입 → Refresh Token 쿠키
			Long userId = socialLoginService.findOrSignUp(profile);
			String refreshToken = refreshTokenStore.issue(userId);
			response.addHeader(HttpHeaders.SET_COOKIE,
					RefreshTokenCookie.of(refreshToken, refreshTokenStore.getValiditySeconds()).toString());
		} catch (ProofException e) {
			redirectToLogin(response, e.getErrorCode());
			return;
		} catch (RuntimeException e) {
			log.error("소셜 로그인 처리 중 오류", e);
			redirectToLogin(response, ErrorCode.SOCIAL_LOGIN_FAILED);
			return;
		}

		// 3. 프론트로 — 여기서 Access Token을 받는다
		response.sendRedirect(frontendUrl + "/social/callback");
	}

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		endSession(request);

		// 사용자가 동의 화면에서 취소한 것은 오류가 아니다
		if (exception instanceof OAuth2AuthenticationException e
				&& OAuth2ErrorCodes.ACCESS_DENIED.equals(e.getError().getErrorCode())) {
			response.sendRedirect(frontendUrl + "/login");
			return;
		}
		log.warn("소셜 로그인 실패: {}", exception.getMessage());
		redirectToLogin(response, ErrorCode.SOCIAL_LOGIN_FAILED);
	}

	/** 주소에는 문장 대신 오류 코드만 싣는다 */
	private void redirectToLogin(HttpServletResponse response, ErrorCode code) throws IOException {
		response.sendRedirect(frontendUrl + "/login?error=" + code.name());
	}

	/** 제공자에 다녀오는 동안만 쓴 세션을 지운다 (이후 인증은 JWT로만) */
	private static void endSession(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session != null) {
			session.invalidate();
		}
	}
}
