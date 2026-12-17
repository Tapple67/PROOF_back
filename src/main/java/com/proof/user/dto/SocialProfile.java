package com.proof.user.dto;

import java.util.Map;

import com.proof.user.entity.SocialProvider;

/**
 * 소셜 로그인으로 받은 회원 정보 — 제공자마다 다른 이름을 우리 이름으로 맞춘다
 *
 * @param email 제공자가 확인한 이메일만 (없거나 확인되지 않았으면 null)
 */
public record SocialProfile(SocialProvider provider, String providerUserId, String email, String name) {

	/** 깃허브 확인된 이메일을 담아 두는 속성 이름 (SocialOAuth2UserService가 채운다) */
	public static final String GITHUB_VERIFIED_EMAIL = "verified_email";

	/** @param registrationId 설정 파일의 제공자 이름 (google, github) */
	public static SocialProfile of(String registrationId, Map<String, Object> attributes) {
		return switch (registrationId) {
			case "google" -> fromGoogle(attributes);
			case "github" -> fromGithub(attributes);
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

	/**
	 * 깃허브 응답: id(숫자) · login(아이디) · name(없을 수 있음).
	 * <p>깃허브 기본 응답의 email은 비공개면 null이고 확인 여부도 없어 쓰지 않는다.
	 * 확인된 대표 이메일은 SocialOAuth2UserService가 따로 받아 verified_email에 넣어 둔다.
	 */
	public static SocialProfile fromGithub(Map<String, Object> attributes) {
		Object name = attributes.get("name");
		return new SocialProfile(
				SocialProvider.GITHUB,
				String.valueOf(attributes.get("id")),
				(String) attributes.get(GITHUB_VERIFIED_EMAIL),
				name != null ? (String) name : (String) attributes.get("login"));
	}
}
