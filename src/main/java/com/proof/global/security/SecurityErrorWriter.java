package com.proof.global.security;

import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Security 단계(필터)에서 나는 401 · 403을 공통 응답 형식 JSON으로 쓴다.
 * <p>필터는 Controller 앞에서 동작해서 GlobalExceptionHandler까지 가지 않으므로 직접 응답을 쓴다.
 */
@Component
public class SecurityErrorWriter {

	private final ObjectMapper objectMapper;

	public SecurityErrorWriter(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public void write(HttpServletResponse response, ErrorCode code) throws IOException {
		response.setStatus(code.getStatus().value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.fail(code)));
	}
}
