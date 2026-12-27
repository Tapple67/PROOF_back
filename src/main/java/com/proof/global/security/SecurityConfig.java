package com.proof.global.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.DispatcherType;

/**
 * 경로별 접근 규칙 · JWT 필터 등록 · 소셜 로그인 · 비밀번호 암호화 (API 세부 명세 3-3)
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity // Controller 메서드에 @PreAuthorize("hasRole('PERSONAL')") 등을 쓸 수 있게
public class SecurityConfig {

	/** 소셜 로그인 시작 주소 (+ /google · /github) */
	private static final String OAUTH2_AUTHORIZE_URI = "/api/v1/auth/oauth2/authorize";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JwtProvider jwtProvider,
			RestAuthenticationEntryPoint entryPoint, RestAccessDeniedHandler accessDeniedHandler,
			SocialLoginHandler socialLoginHandler, SocialOAuth2UserService socialOAuth2UserService,
			ClientRegistrationRepository clientRegistrationRepository) throws Exception {
		http
				// 쿠키 세션을 쓰지 않으므로 CSRF 보호 · 세션 · 기본 로그인 화면을 끈다
				.csrf(csrf -> csrf.disable())
				.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.formLogin(form -> form.disable())
				.httpBasic(basic -> basic.disable())
				.logout(logout -> logout.disable())
				// 위에서부터 처음 맞는 규칙이 적용된다
				.authorizeHttpRequests(auth -> auth
						// SSE 연결이 끝날 때 같은 요청이 한 번 더 지나간다 — 처음 요청에서 이미 권한을 확인했다
						.dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
						.requestMatchers("/api/v1/auth/logout").authenticated()
						.requestMatchers("/api/v1/auth/**").permitAll()
						.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
						.requestMatchers("/api/v1/company/**").hasRole("COMPANY")
						.requestMatchers("/api/v1/push-tokens/**").hasRole("PERSONAL") // 앱 알림은 개인 회원만
						.requestMatchers("/api/v1/experiences/**").hasRole("PERSONAL") // 경험 공간은 개인 회원만
						.requestMatchers("/internal/**").permitAll() // 내부 키(X-Internal-Key)는 따로 검사
						// 서버 지표 — 관리 포트(8081)에서만 열린다. 8080으로는 404. 배포 서버는 8081을 밖에 열지 않는다
						.requestMatchers("/actuator/health", "/actuator/prometheus").permitAll()
						.requestMatchers("/error").permitAll()       // 막으면 실제 오류가 401로 덮인다
						.anyRequest().authenticated())
				.exceptionHandling(e -> e
						.authenticationEntryPoint(entryPoint)        // 401
						.accessDeniedHandler(accessDeniedHandler))   // 403
				// 소셜 로그인 — 주소를 /api/v1/auth 아래에 둬서 위의 permitAll과 프론트의 /api 프록시를 그대로 쓴다
				.oauth2Login(oauth -> oauth
						.authorizationEndpoint(a -> a.baseUri(OAUTH2_AUTHORIZE_URI)  // + /google · /github → 제공자로 보냄
								// 주소에 ?app=1이 붙으면 앱에서 온 로그인 — 끝나고 앱으로 돌려보낸다
								.authorizationRequestResolver(new SocialAppAuthorizationRequestResolver(
										clientRegistrationRepository, OAUTH2_AUTHORIZE_URI)))
						.redirectionEndpoint(r -> r.baseUri("/api/v1/auth/oauth2/callback/*"))   // 제공자가 돌려보내는 주소
						.userInfoEndpoint(u -> u.userService(socialOAuth2UserService))         // 깃허브는 확인된 이메일을 따로 받는다
						.successHandler(socialLoginHandler)
						.failureHandler(socialLoginHandler))
				// @Component 없이 여기서 직접 만들어 Security에만 등록한다
				.addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class);
		return http.build();
	}

	/** 회원가입 · 로그인에서 쓰는 BCrypt (strength 기본 10) */
	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/**
	 * 비어 있는 사용자 저장소 — 이게 없으면 Spring Boot가 임시 계정("user" + 랜덤 비밀번호)을 만든다.
	 * 우리는 JWT로만 인증하므로 비워 둔다.
	 */
	@Bean
	UserDetailsService userDetailsService() {
		return new InMemoryUserDetailsManager();
	}
}
