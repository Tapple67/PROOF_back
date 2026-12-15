package com.proof.company.client;

import java.net.http.HttpClient;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.proof.company.dto.BusinessOcrResponse;

/**
 * 사업자등록증 읽기 — Python AI 서버(POST /ocr/business-registration)가 Gemini로 읽는다
 * <p>실패하면 예외 대신 빈 결과를 돌려준다. 가입 화면은 빈칸으로 두고 사용자가 직접 입력한다.
 */
@Component
public class BusinessOcrClient {

	private static final Logger log = LoggerFactory.getLogger(BusinessOcrClient.class);

	private final RestClient pythonClient;

	public BusinessOcrClient(@Value("${proof.python.base-url:http://127.0.0.1:8000}") String baseUrl,
			@Value("${proof.python.internal-api-key:${INTERNAL_API_KEY:}}") String internalApiKey) {
		// 다른 Python 연동과 같은 HTTP/1.1 설정 (HTTP/2 업그레이드를 시도하면 Python이 본문을 못 읽음)
		HttpClient httpClient = HttpClient.newBuilder()
				.version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(Duration.ofSeconds(5))
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		// 가입 화면에서 기다리고 있으므로 너무 오래 잡지 않는다 (보통 5초 안팎)
		requestFactory.setReadTimeout(Duration.ofSeconds(30));

		RestClient.Builder builder = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory);
		if (!internalApiKey.isBlank()) {
			builder.defaultHeader("X-Internal-Key", internalApiKey);
		}
		this.pythonClient = builder.build();
	}

	/**
	 * @param file      등록증 파일 내용
	 * @param mediaType PDF · JPG · PNG
	 */
	public BusinessOcrResponse read(byte[] file, MediaType mediaType) {
		try {
			BusinessOcrResponse result = pythonClient.post()
					.uri("/ocr/business-registration")
					.contentType(mediaType)   // 파일 내용을 본문에 그대로 (multipart 아님)
					.body(file)
					.retrieve()
					.body(BusinessOcrResponse.class);
			return result == null ? BusinessOcrResponse.empty() : result;
		} catch (RestClientException e) {
			log.warn("사업자등록증 읽기 실패: {}", e.getMessage());
			return BusinessOcrResponse.empty();
		}
	}
}
