package com.proof.global.security;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** 경로별 접근 규칙(SecurityConfig) · JWT 필터 · 401/403 응답 형식 */
class SecurityRulesTest extends IntegrationTestSupport {

	@Autowired
	MockMvc mockMvc;

	@Test
	@DisplayName("토큰 없이 보호된 경로 → 401 UNAUTHORIZED")
	void noToken() throws Exception {
		mockMvc.perform(get("/api/v1/users/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}

	@Test
	@DisplayName("개인 토큰 → 내 정보 200, LoginUser가 Controller까지 전달됨")
	void personalTokenReachesController() throws Exception {
		mockMvc.perform(get("/api/v1/users/me").header("Authorization", personalToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.userId").value(PERSONAL_ID))
				.andExpect(jsonPath("$.data.role").value("PERSONAL"));
	}

	@Test
	@DisplayName("만료된 토큰 → 401 TOKEN_EXPIRED")
	void expiredTokenRejected() throws Exception {
		JwtProvider expired = new JwtProvider(TEST_JWT_SECRET, -1);
		String token = expired.createAccessToken(new LoginUser(PERSONAL_ID, UserRole.PERSONAL, null));

		mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer " + token))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("TOKEN_EXPIRED"));
	}

	@Test
	@DisplayName("형식이 깨진 토큰 → 401 INVALID_TOKEN")
	void malformedTokenRejected() throws Exception {
		mockMvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer not.a.jwt"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
	}

	@Test
	@DisplayName("다른 키로 서명한 토큰 → 401 INVALID_TOKEN")
	void otherKeyTokenRejected() throws Exception {
		String otherSecret = java.util.Base64.getEncoder().encodeToString("another-secret-key-32-bytes-long".getBytes());
		String token = new JwtProvider(otherSecret, 1800)
				.createAccessToken(new LoginUser(ADMIN_ID, UserRole.ADMIN, null));

		mockMvc.perform(get("/api/v1/admin/companies").header("Authorization", "Bearer " + token))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("INVALID_TOKEN"));
	}

	@Test
	@DisplayName("개인 · 기업 토큰으로 관리자 경로 → 403 FORBIDDEN")
	void notAdmin() throws Exception {
		mockMvc.perform(get("/api/v1/admin/reports").header("Authorization", personalToken()))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
		mockMvc.perform(get("/api/v1/admin/companies").header("Authorization", companyToken()))
				.andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("기업 토큰으로 @PreAuthorize 개인 회원 API → 403 FORBIDDEN")
	void personalOnlyMethod() throws Exception {
		mockMvc.perform(post("/api/v1/recommendations").header("Authorization", companyToken())
						.contentType("application/json").content("{\"documentVersionIds\":[1]}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
	}

	@Test
	@DisplayName("관리자 토큰으로 관리자 경로 → 200")
	void adminAllowed() throws Exception {
		mockMvc.perform(get("/api/v1/admin/companies").header("Authorization", adminToken()))
				.andExpect(status().isOk());
	}

	@Test
	@DisplayName("/api/v1/auth/** 는 토큰 없이 들어갈 수 있다 (401이 아님)")
	void authPathPermitted() throws Exception {
		mockMvc.perform(post("/api/v1/auth/demo-login"))
				.andExpect(result -> assertNotEquals(401, result.getResponse().getStatus()));
	}
}
