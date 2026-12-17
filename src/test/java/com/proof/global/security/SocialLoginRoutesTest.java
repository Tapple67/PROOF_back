package com.proof.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.UriComponentsBuilder;

import com.proof.support.IntegrationTestSupport;

/** 소셜 로그인 주소 — 구글로 보내기 · 돌아온 요청 검사 */
class SocialLoginRoutesTest extends IntegrationTestSupport {

	@Autowired
	MockMvc mockMvc;

	@Test
	@DisplayName("시작 주소 → 구글 로그인 화면으로 (돌아올 주소 · 요청 범위 · state 포함)")
	void redirectsToGoogle() throws Exception {
		String location = mockMvc.perform(get("/api/v1/auth/oauth2/authorize/google"))
				.andExpect(status().is3xxRedirection())
				.andReturn().getResponse().getRedirectedUrl();

		var uri = UriComponentsBuilder.fromUriString(location).build();
		assertThat(uri.getHost()).isEqualTo("accounts.google.com");
		assertThat(uri.getQueryParams().getFirst("redirect_uri"))
				.isEqualTo("http://localhost/api/v1/auth/oauth2/callback/google");
		assertThat(uri.getQueryParams().getFirst("scope")).isEqualTo("email%20profile");
		assertThat(uri.getQueryParams().getFirst("state")).isNotBlank();
	}

	@Test
	@DisplayName("시작 주소 → 깃허브 로그인 화면으로 (비공개 이메일까지 읽는 user:email 범위 포함)")
	void redirectsToGithub() throws Exception {
		String location = mockMvc.perform(get("/api/v1/auth/oauth2/authorize/github"))
				.andExpect(status().is3xxRedirection())
				.andReturn().getResponse().getRedirectedUrl();

		var uri = UriComponentsBuilder.fromUriString(location).build();
		assertThat(uri.getHost()).isEqualTo("github.com");
		assertThat(uri.getPath()).isEqualTo("/login/oauth/authorize");
		assertThat(uri.getQueryParams().getFirst("redirect_uri"))
				.isEqualTo("http://localhost/api/v1/auth/oauth2/callback/github");
		assertThat(uri.getQueryParams().getFirst("scope")).isEqualTo("read:user%20user:email");
		assertThat(uri.getQueryParams().getFirst("state")).isNotBlank();
	}

	@Test
	@DisplayName("우리가 시작하지 않은 콜백(state 없음 · 다름)은 로그인시키지 않는다")
	void rejectsForgedCallback() throws Exception {
		mockMvc.perform(get("/api/v1/auth/oauth2/callback/google").param("code", "forged").param("state", "forged"))
				.andExpect(redirectedUrl("http://localhost:5173/login?error=SOCIAL_LOGIN_FAILED"));
	}
}
