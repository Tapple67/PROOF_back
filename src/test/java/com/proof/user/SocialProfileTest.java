package com.proof.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.proof.user.dto.SocialProfile;
import com.proof.user.entity.SocialProvider;

/** 제공자 응답 → 우리 회원 정보 (DB 없이) */
class SocialProfileTest {

	@Test
	@DisplayName("깃허브 — 숫자 id는 문자열로, 확인된 이메일은 verified_email에서, 기본 email은 쓰지 않는다")
	void github() {
		Map<String, Object> attributes = new HashMap<>();
		attributes.put("id", 1234567);
		attributes.put("login", "proof-dev");
		attributes.put("name", "프루프");
		attributes.put("email", "public@example.com");
		attributes.put(SocialProfile.GITHUB_VERIFIED_EMAIL, "verified@example.com");

		SocialProfile profile = SocialProfile.of("github", attributes);

		assertThat(profile).isEqualTo(
				new SocialProfile(SocialProvider.GITHUB, "1234567", "verified@example.com", "프루프"));
	}

	@Test
	@DisplayName("깃허브 — 이름이 없으면 아이디(login), 확인된 이메일이 없으면 null")
	void githubWithoutNameAndEmail() {
		Map<String, Object> attributes = new HashMap<>();
		attributes.put("id", 7L);
		attributes.put("login", "proof-dev");
		attributes.put("name", null);
		attributes.put("email", "public@example.com");

		SocialProfile profile = SocialProfile.of("github", attributes);

		assertThat(profile.name()).isEqualTo("proof-dev");
		assertThat(profile.email()).isNull();
		assertThat(profile.providerUserId()).isEqualTo("7");
	}
}
