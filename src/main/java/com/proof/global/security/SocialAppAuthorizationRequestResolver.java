package com.proof.global.security;

import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 소셜 로그인 시작 주소에 {@code ?app=1}이 붙어 있으면 "앱에서 온 로그인"으로 표시해 둔다
 * <p>제공자(구글 · 깃허브)에 다녀오는 동안만 쓰는 세션에 표시하고, 끝나면 {@link SocialLoginHandler}가 읽어
 * 웹 대신 앱 주소로 돌려보낸다. 나머지는 Spring 기본 동작 그대로.
 */
public class SocialAppAuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {

	/** 세션에 남기는 표시 이름 */
	public static final String APP_ATTRIBUTE = "proof.social.app";

	private final DefaultOAuth2AuthorizationRequestResolver delegate;

	public SocialAppAuthorizationRequestResolver(ClientRegistrationRepository repository, String baseUri) {
		this.delegate = new DefaultOAuth2AuthorizationRequestResolver(repository, baseUri);
	}

	@Override
	public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
		return mark(request, delegate.resolve(request));
	}

	@Override
	public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
		return mark(request, delegate.resolve(request, clientRegistrationId));
	}

	private static OAuth2AuthorizationRequest mark(HttpServletRequest request, OAuth2AuthorizationRequest result) {
		// 소셜 로그인 시작 요청일 때만 (그 밖의 요청은 null이 온다)
		if (result != null) {
			if ("1".equals(request.getParameter("app"))) {
				request.getSession().setAttribute(APP_ATTRIBUTE, Boolean.TRUE);
			} else if (request.getSession(false) != null) {
				request.getSession(false).removeAttribute(APP_ATTRIBUTE);
			}
		}
		return result;
	}
}
