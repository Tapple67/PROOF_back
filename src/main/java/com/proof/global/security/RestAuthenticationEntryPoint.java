package com.proof.global.security;

import com.proof.global.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 401 — 로그인이 필요한 경로에 로그인 정보 없이 왔을 때
 * <p>필터가 남긴 이름표(jwtError)가 있으면 그 코드(TOKEN_EXPIRED · INVALID_TOKEN), 없으면 UNAUTHORIZED
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final SecurityErrorWriter errorWriter;

	public RestAuthenticationEntryPoint(SecurityErrorWriter errorWriter) {
		this.errorWriter = errorWriter;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		Object jwtError = request.getAttribute(JwtAuthenticationFilter.JWT_ERROR_ATTR);
		ErrorCode code = jwtError instanceof ErrorCode c ? c : ErrorCode.UNAUTHORIZED;
		errorWriter.write(response, code);
	}
}
