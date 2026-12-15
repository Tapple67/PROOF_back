package com.proof.global.common.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Python AI 서버를 호출하는 RestClient 설정.
 * 모든 요청에 내부 키(X-Internal-Key) 헤더를 붙인다.
 */
@Configuration
public class PythonClientConfig {

    @Value("${proof.python.base-url:http://127.0.0.1:8000}")
    private String baseUrl;

    @Value("${proof.python.internal-api-key:${INTERNAL_API_KEY:}}")
    private String internalApiKey;

    // 임베딩 · 추천 · 첨삭 · Gemini 판정 (응답 대기 120초)
    @Bean
    RestClient pythonClient() {
        return build(Duration.ofSeconds(120));
    }

    // 문단 검색 (응답 대기 15초)
    @Bean
    RestClient pythonSearchClient() {
        return build(Duration.ofSeconds(15));
    }

    private RestClient build(Duration readTimeout) {
        // FastAPI에 JSON 본문을 전달할 때 HTTP/1.1을 사용한다.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory);

        if (!internalApiKey.isBlank()) {
            builder.defaultHeader("X-Internal-Key", internalApiKey);
        }
        return builder.build();
    }
}
