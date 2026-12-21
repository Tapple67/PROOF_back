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
	private final SocialAppCodeStore appCodeStore;
	private final String appRedirectUrl;

	public SocialLoginHandler(SocialLoginService socialLoginService, RefreshTokenStore refreshTokenStore,
			@Value("${app.frontend-url}") String frontendUrl, SocialAppCodeStore appCodeStore,
			@Value("${app.mobile-redirect-url:proofapp://social}") String appRedirectUrl) {
		this.socialLoginService = socialLoginService;
		this.refreshTokenStore = refreshTokenStore;
		this.frontendUrl = frontendUrl;
		this.appCodeStore = appCodeStore;
		this.appRedirectUrl = appRedirectUrl;
	}

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
			Authentication authentication) throws IOException {
		boolean fromApp = endSession(request);
		try {
			// 1. 제공자가 준 정보를 우리 형식으로
			OAuth2AuthenticationToken token = (OAuth2AuthenticationToken) authentication;
			SocialProfile profile = SocialProfile.of(
					token.getAuthorizedClientRegistrationId(), token.getPrincipal().getAttributes());

			// 2. 회원 찾기 · 가입
			Long userId = socialLoginService.findOrSignUp(profile);

			// 앱 — 쿠키를 앱이 읽을 수 없으므로 1회용 코드를 앱 주소로 넘긴다. 앱이 코드를 토큰으로 바꾼다
			if (fromApp) {
				response.sendRedirect(appRedirectUrl + "?code=" + appCodeStore.issue(userId));
				return;
			}

			// 웹 — Refresh Token 쿠키
			String refreshToken = refreshTokenStore.issue(userId);
			response.addHeader(HttpHeaders.SET_COOKIE,
					RefreshTokenCookie.of(refreshToken, refreshTokenStore.getValiditySeconds()).toString());
		} catch (ProofException e) {
			redirectToLogin(response, fromApp, e.getErrorCode().name());
			return;
		} catch (RuntimeException e) {
			log.error("소셜 로그인 처리 중 오류", e);
			redirectToLogin(response, fromApp, ErrorCode.SOCIAL_LOGIN_FAILED.name());
			return;
		}

		// 3. 프론트로 — 여기서 Access Token을 받는다
		response.sendRedirect(frontendUrl + "/social/callback");
	}

	@Override
	public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException exception) throws IOException {
		boolean fromApp = endSession(request);

		// 사용자가 동의 화면에서 취소한 것은 오류가 아니다 (앱은 취소라고 알려 준다)
		if (exception instanceof OAuth2AuthenticationException e
				&& OAuth2ErrorCodes.ACCESS_DENIED.equals(e.getError().getErrorCode())) {
			if (fromApp) {
				response.sendRedirect(appRedirectUrl + "?error=" + OAuth2ErrorCodes.ACCESS_DENIED);
			} else {
				response.sendRedirect(frontendUrl + "/login");
			}
			return;
		}
		log.warn("소셜 로그인 실패: {}", exception.getMessage());
		redirectToLogin(response, fromApp, ErrorCode.SOCIAL_LOGIN_FAILED.name());
	}

	/** 주소에는 문장 대신 오류 코드만 싣는다 — 웹은 로그인 화면, 앱은 앱 주소로 */
	private void redirectToLogin(HttpServletResponse response, boolean fromApp, String code) throws IOException {
		response.sendRedirect((fromApp ? appRedirectUrl + "?error=" : frontendUrl + "/login?error=") + code);
	}

	/**
	 * 제공자에 다녀오는 동안만 쓴 세션을 지운다 (이후 인증은 JWT로만)
	 *
	 * @return 앱에서 시작한 로그인인지 ({@link SocialAppAuthorizationRequestResolver}가 남긴 표시)
	 */
	private static boolean endSession(HttpServletRequest request) {
		HttpSession session = request.getSession(false);
		if (session == null) {
			return false;
		}
		boolean fromApp = Boolean.TRUE.equals(session.getAttribute(SocialAppAuthorizationRequestResolver.APP_ATTRIBUTE));
		session.invalidate();
		return fromApp;
	}
}
