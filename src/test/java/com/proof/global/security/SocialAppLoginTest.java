package com.proof.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.proof.support.IntegrationTestSupport;
import com.proof.user.repository.UserRepository;

/** 앱 소셜 로그인 — ?app=1 표시 · 앱 주소로 1회용 코드 · 코드를 토큰으로 */
class SocialAppLoginTest extends IntegrationTestSupport {

	private static final String APP = "proofapp://social";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	SocialLoginHandler handler;

	@Autowired
	SocialAppCodeStore codeStore;

	@Autowired
	UserRepository userRepository;

	@Test
	@DisplayName("시작 주소에 ?app=1 → 구글로 보내면서 세션에 앱 표시, 없으면 표시 안 함")
	void marksAppLogin() throws Exception {
		MvcResult app = mockMvc.perform(get("/api/v1/auth/oauth2/authorize/google").param("app", "1"))
				.andExpect(status().is3xxRedirection()).andReturn();
		assertThat(app.getResponse().getRedirectedUrl()).startsWith("https://accounts.google.com/");
		assertThat(app.getRequest().getSession().getAttribute(SocialAppAuthorizationRequestResolver.APP_ATTRIBUTE))
				.isEqualTo(Boolean.TRUE);

		MvcResult web = mockMvc.perform(get("/api/v1/auth/oauth2/authorize/google"))
				.andExpect(status().is3xxRedirection()).andReturn();
		assertThat(web.getRequest().getSession().getAttribute(SocialAppAuthorizationRequestResolver.APP_ATTRIBUTE))
				.isNull();
	}

	@Test
	@DisplayName("앱에서 시작한 로그인 성공 → 쿠키 없이 앱 주소로 1회용 코드, 코드는 그 회원의 것")
	void successRedirectsToApp() throws Exception {
		MockHttpServletResponse response = new MockHttpServletResponse();
		handler.onAuthenticationSuccess(appRequest(), response, google("g-app-1", "app-social@example.com"));

		String url = response.getRedirectedUrl();
		assertThat(url).startsWith(APP + "?code=");
		assertThat(response.getHeader("Set-Cookie")).isNull();
		Long userId = codeStore.consume(url.substring((APP + "?code=").length())).orElseThrow();
		assertThat(userRepository.findById(userId).orElseThrow().getEmail()).isEqualTo("app-social@example.com");
	}

	@Test
	@DisplayName("앱에서 시작한 로그인 실패 · 취소 → 앱 주소로 오류 코드")
	void failureRedirectsToApp() throws Exception {
		MockHttpServletResponse duplicated = new MockHttpServletResponse();
		handler.onAuthenticationSuccess(appRequest(), duplicated, google("g-app-2", "admin@proof.example.com"));
		assertThat(duplicated.getRedirectedUrl()).isEqualTo(APP + "?error=EMAIL_DUPLICATED");

		MockHttpServletResponse canceled = new MockHttpServletResponse();
		handler.onAuthenticationFailure(appRequest(), canceled, new OAuth2AuthenticationException("access_denied"));
		assertThat(canceled.getRedirectedUrl()).isEqualTo(APP + "?error=access_denied");

		MockHttpServletResponse failed = new MockHttpServletResponse();
		handler.onAuthenticationFailure(appRequest(), failed,
				new OAuth2AuthenticationException("invalid_token_response"));
		assertThat(failed.getRedirectedUrl()).isEqualTo(APP + "?error=SOCIAL_LOGIN_FAILED");
	}

	@Test
	@DisplayName("코드 → 일반 로그인과 같은 응답(Access 본문 · Refresh 쿠키), 같은 코드 다시 쓰면 401")
	void exchangesCodeOnce() throws Exception {
		String code = codeStore.issue(PERSONAL_ID);
		String body = "{\"code\":\"" + code + "\"}";

		mockMvc.perform(post("/api/v1/auth/oauth2/app-token").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.data.user.userId").value(PERSONAL_ID))
				.andExpect(jsonPath("$.data.user.role").value("PERSONAL"))
				.andExpect(cookie().exists(RefreshTokenCookie.NAME));

		mockMvc.perform(post("/api/v1/auth/oauth2/app-token").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("SOCIAL_LOGIN_FAILED"));

		mockMvc.perform(post("/api/v1/auth/oauth2/app-token").contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("1분이 지난 코드는 쓸 수 없다")
	void expiredCode() {
		Instant start = Instant.parse("2026-12-21T00:00:00Z");
		MutableClock clock = new MutableClock(start);
		SocialAppCodeStore store = new SocialAppCodeStore(clock);

		String fresh = store.issue(1L);
		String old = store.issue(2L);
		clock.now = start.plus(SocialAppCodeStore.VALIDITY).plusSeconds(1);

		assertThat(store.consume(old)).isEmpty();
		clock.now = start;
		assertThat(store.consume(fresh)).contains(1L);
		assertThat(store.consume("")).isEmpty();
	}

	private static MockHttpServletRequest appRequest() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(SocialAppAuthorizationRequestResolver.APP_ATTRIBUTE, Boolean.TRUE);
		request.setSession(session);
		return request;
	}

	private static OAuth2AuthenticationToken google(String sub, String email) {
		Map<String, Object> attributes = new HashMap<>();
		attributes.put("sub", sub);
		attributes.put("email", email);
		attributes.put("email_verified", true);
		attributes.put("name", "앱사용자");
		return new OAuth2AuthenticationToken(new DefaultOAuth2User(List.of(), attributes, "sub"), List.of(), "google");
	}

	/** 시각을 바꿀 수 있는 시계 */
	static class MutableClock extends Clock {
		Instant now;

		MutableClock(Instant now) {
			this.now = now;
		}

		@Override
		public Instant instant() {
			return now;
		}

		@Override
		public ZoneOffset getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(java.time.ZoneId zone) {
			return this;
		}
	}
}
