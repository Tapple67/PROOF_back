package com.proof.global.security;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.proof.user.dto.SocialProfile;

import lombok.extern.slf4j.Slf4j;

/**
 * 소셜 로그인 회원 정보 받기 — 기본 동작에 깃허브 이메일 조회만 더한다.
 * <p>깃허브 기본 응답(/user)은 이메일을 비공개로 둔 회원이면 email이 null이고, 확인된 이메일인지도 알려 주지 않는다.
 * 그래서 /user/emails를 한 번 더 불러 "대표(primary)이면서 확인된(verified)" 이메일을 verified_email에 넣는다.
 * 못 찾으면 넣지 않고, 가입 단계에서 SOCIAL_EMAIL_REQUIRED로 막힌다.
 */
@Slf4j
@Component
public class SocialOAuth2UserService extends DefaultOAuth2UserService {

	private static final String GITHUB = "github";

	private final RestClient github = RestClient.builder()
			.baseUrl("https://api.github.com")
			.defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
			.build();

	@Override
	public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
		OAuth2User user = super.loadUser(userRequest);
		if (!GITHUB.equals(userRequest.getClientRegistration().getRegistrationId())) {
			return user;
		}

		String email = verifiedPrimaryEmail(fetchGithubEmails(userRequest.getAccessToken().getTokenValue()));
		if (email == null) {
			return user;
		}
		Map<String, Object> attributes = new HashMap<>(user.getAttributes());
		attributes.put(SocialProfile.GITHUB_VERIFIED_EMAIL, email);
		String nameKey = userRequest.getClientRegistration()
				.getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName();
		return new DefaultOAuth2User(user.getAuthorities(), attributes, nameKey);
	}

	/** 깃허브 이메일 목록 — 실패하면 빈 목록 (로그인 자체는 이메일 없음으로 처리) */
	private List<Map<String, Object>> fetchGithubEmails(String accessToken) {
		try {
			List<Map<String, Object>> emails = github.get()
					.uri("/user/emails")
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
					.retrieve()
					.body(new ParameterizedTypeReference<List<Map<String, Object>>>() {});
			return emails != null ? emails : List.of();
		} catch (RestClientException e) {
			log.warn("깃허브 이메일 조회 실패: {}", e.getMessage());
			return List.of();
		}
	}

	/** 대표이면서 확인된 이메일 하나 — 없으면 null */
	static String verifiedPrimaryEmail(List<Map<String, Object>> emails) {
		return emails.stream()
				.filter(e -> Boolean.TRUE.equals(e.get("primary")) && Boolean.TRUE.equals(e.get("verified")))
				.map(e -> (String) e.get("email"))
				.findFirst()
				.orElse(null);
	}
}
