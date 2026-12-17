package com.proof.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 깃허브 이메일 목록에서 고를 이메일 (DB 없이) */
class SocialOAuth2UserServiceTest {

	@Test
	@DisplayName("대표이면서 확인된 이메일만 고른다")
	void picksPrimaryVerified() {
		List<Map<String, Object>> emails = List.of(
				Map.of("email", "other@example.com", "primary", false, "verified", true),
				Map.of("email", "main@example.com", "primary", true, "verified", true));

		assertThat(SocialOAuth2UserService.verifiedPrimaryEmail(emails)).isEqualTo("main@example.com");
	}

	@Test
	@DisplayName("대표 이메일이 확인 전이거나 목록이 비면 null")
	void noVerifiedPrimary() {
		List<Map<String, Object>> emails = List.of(
				Map.of("email", "main@example.com", "primary", true, "verified", false),
				Map.of("email", "other@example.com", "primary", false, "verified", true));

		assertThat(SocialOAuth2UserService.verifiedPrimaryEmail(emails)).isNull();
		assertThat(SocialOAuth2UserService.verifiedPrimaryEmail(List.of())).isNull();
	}
}
