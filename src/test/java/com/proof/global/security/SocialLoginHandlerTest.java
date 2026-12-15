package com.proof.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;

import com.proof.support.IntegrationTestSupport;
import com.proof.user.repository.UserRepository;

/** 소셜 로그인 성공 · 실패 처리 — 쿠키와 이동 주소 */
class SocialLoginHandlerTest extends IntegrationTestSupport {

	private static final String FRONT = "http://localhost:5173";

	@Autowired
	SocialLoginHandler handler;

	@Autowired
	RefreshTokenStore refreshTokenStore;

	@Autowired
	UserRepository userRepository;

	@Test
	@DisplayName("성공 → Refresh Token 쿠키를 주고 프론트로, 임시 세션은 지운다")
	void success() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpSession session = new MockHttpSession();
		request.setSession(session);
		MockHttpServletResponse response = new MockHttpServletResponse();

		handler.onAuthenticationSuccess(request, response, google("g-1", "social@example.com", true));

		assertThat(response.getRedirectedUrl()).isEqualTo(FRONT + "/social/callback");
		assertThat(response.getHeader("Set-Cookie"))
				.contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=1209600");
		assertThat(session.isInvalid()).isTrue();

		// 쿠키의 토큰이 방금 가입한 회원의 것인지
		Long userId = refreshTokenStore.consume(response.getCookie(RefreshTokenCookie.NAME).getValue()).orElseThrow();
		assertThat(userRepository.findById(userId).orElseThrow().getEmail()).isEqualTo("social@example.com");
	}

	@Test
	@DisplayName("이미 가입된 이메일 · 확인 안 된 이메일 → 쿠키 없이 오류 코드와 함께 로그인 화면으로")
	void rejected() throws Exception {
		MockHttpServletResponse duplicated = new MockHttpServletResponse();
		handler.onAuthenticationSuccess(new MockHttpServletRequest(), duplicated,
				google("g-2", "admin@proof.example.com", true));
		assertThat(duplicated.getRedirectedUrl()).isEqualTo(FRONT + "/login?error=EMAIL_DUPLICATED");
		assertThat(duplicated.getHeader("Set-Cookie")).isNull();

		MockHttpServletResponse unverified = new MockHttpServletResponse();
		handler.onAuthenticationSuccess(new MockHttpServletRequest(), unverified, google("g-3", "a@example.com", false));
		assertThat(unverified.getRedirectedUrl()).isEqualTo(FRONT + "/login?error=SOCIAL_EMAIL_REQUIRED");
		assertThat(unverified.getHeader("Set-Cookie")).isNull();
	}

	@Test
	@DisplayName("동의 화면에서 취소 → 오류 없이 로그인 화면, 그 밖의 실패 → SOCIAL_LOGIN_FAILED")
	void failure() throws Exception {
		MockHttpServletResponse canceled = new MockHttpServletResponse();
		handler.onAuthenticationFailure(new MockHttpServletRequest(), canceled,
				new OAuth2AuthenticationException("access_denied"));
		assertThat(canceled.getRedirectedUrl()).isEqualTo(FRONT + "/login");

		MockHttpServletResponse failed = new MockHttpServletResponse();
		handler.onAuthenticationFailure(new MockHttpServletRequest(), failed,
				new OAuth2AuthenticationException("invalid_token_response"));
		assertThat(failed.getRedirectedUrl()).isEqualTo(FRONT + "/login?error=SOCIAL_LOGIN_FAILED");
	}

	private static OAuth2AuthenticationToken google(String sub, String email, boolean verified) {
		Map<String, Object> attributes = new HashMap<>();
		attributes.put("sub", sub);
		attributes.put("email", email);
		attributes.put("email_verified", verified);
		attributes.put("name", "홍길동");
		return new OAuth2AuthenticationToken(new DefaultOAuth2User(List.of(), attributes, "sub"), List.of(), "google");
	}
}
