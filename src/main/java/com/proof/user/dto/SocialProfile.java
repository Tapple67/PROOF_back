package com.proof.user.dto;

import java.util.Map;

import com.proof.user.entity.SocialProvider;

/**
 * 소셜 로그인으로 받은 회원 정보 — 제공자마다 다른 이름을 우리 이름으로 맞춘다
 *
 * @param email 제공자가 확인한 이메일만 (없거나 확인되지 않았으면 null)
 */
public record SocialProfile(SocialProvider provider, String providerUserId, String email, String name) {

	/** @param registrationId 설정 파일의 제공자 이름 (google …) */
	public static SocialProfile of(String registrationId, Map<String, Object> attributes) {
		return switch (registrationId) {
			case "google" -> fromGoogle(attributes);
			default -> throw new IllegalArgumentException("지원하지 않는 소셜 로그인: " + registrationId);
		};
	}

	/** 구글 응답: sub(고유 번호) · email · email_verified · name */
	public static SocialProfile fromGoogle(Map<String, Object> attributes) {
		boolean verified = Boolean.parseBoolean(String.valueOf(attributes.get("email_verified")));
		return new SocialProfile(
				SocialProvider.GOOGLE,
				(String) attributes.get("sub"),
				verified ? (String) attributes.get("email") : null,
				(String) attributes.get("name"));
	}
}
