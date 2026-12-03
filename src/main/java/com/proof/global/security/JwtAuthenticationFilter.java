package com.proof.global.security;

import com.proof.global.common.ErrorCode;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 요청마다 Authorization: Bearer 토큰을 읽어 "이 요청은 누구의 것"인지 Security에 알려 준다.
 * <p>누구인지 확인만 한다. 들어가도 되는지(401 · 403)는 SecurityConfig의 경로 규칙이 정한다.
 * <p>@Component를 붙이지 않는다 — 붙이면 일반 서블릿 필터로도 등록돼 두 번 실행된다. SecurityConfig에서 직접 만든다.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private static final String BEARER = "Bearer ";
	/** 토큰 오류 종류를 401 응답(RestAuthenticationEntryPoint)에 전달하는 이름표 */
	public static final String JWT_ERROR_ATTR = "jwtError";

	private final JwtProvider jwtProvider;

	public JwtAuthenticationFilter(JwtProvider jwtProvider) {
		this.jwtProvider = jwtProvider;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String token = resolveToken(request);
		if (token != null) {
			try {
				LoginUser user = jwtProvider.parse(token);
				// principal에 LoginUser를 넣어야 Controller에서 @AuthenticationPrincipal LoginUser로 꺼낼 수 있다
				// 권한은 ROLE_ 접두어를 붙인다 → SecurityConfig의 hasRole("ADMIN")이 ROLE_ADMIN을 찾는다
				var authentication = new UsernamePasswordAuthenticationToken(
						user, null, List.of(new SimpleGrantedAuthority("ROLE_" + user.role().name())));
				SecurityContextHolder.getContext().setAuthentication(authentication);
			} catch (ExpiredJwtException e) {
				request.setAttribute(JWT_ERROR_ATTR, ErrorCode.TOKEN_EXPIRED);
			} catch (JwtException | IllegalArgumentException e) {
				request.setAttribute(JWT_ERROR_ATTR, ErrorCode.INVALID_TOKEN);
			}
		}
		// 토큰이 없거나 틀려도 여기서 응답하지 않고 넘긴다 (로그인 없이 되는 경로도 있으므로)
		chain.doFilter(request, response);
	}

	/** "Bearer xxx"에서 xxx만 꺼낸다. 없으면 null */
	private String resolveToken(HttpServletRequest request) {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null && header.startsWith(BEARER)) {
			return header.substring(BEARER.length());
		}
		return null;
	}
}
