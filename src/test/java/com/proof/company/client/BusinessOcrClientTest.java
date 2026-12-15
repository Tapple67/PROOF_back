package com.proof.company.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.proof.company.dto.BusinessOcrResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** 사업자등록증 읽기 — 가짜 Python 서버(JDK 내장 HttpServer)로 실제 HTTP 요청 · 응답을 확인한다 */
class BusinessOcrClientTest {

	private static final byte[] FILE = "%PDF-1.4 test".getBytes(StandardCharsets.UTF_8);

	private HttpServer server;
	private final AtomicReference<String> path = new AtomicReference<>();
	private final AtomicReference<String> contentType = new AtomicReference<>();
	private final AtomicReference<String> internalKey = new AtomicReference<>();
	private final AtomicReference<byte[]> body = new AtomicReference<>();
	private volatile int status = 200;
	private volatile String responseBody = """
			{"companyName":"프루프랩스","businessRegNo":"123-45-67890","representativeName":"홍길동","openDate":"2020-01-05"}""";

	@BeforeEach
	void start() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", this::handle);
		server.start();
	}

	@AfterEach
	void stop() {
		server.stop(0);
	}

	private void handle(HttpExchange exchange) throws IOException {
		path.set(exchange.getRequestURI().getPath());
		contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
		internalKey.set(exchange.getRequestHeaders().getFirst("X-Internal-Key"));
		body.set(exchange.getRequestBody().readAllBytes());
		byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private BusinessOcrClient client(String internalKey) {
		return new BusinessOcrClient("http://127.0.0.1:" + server.getAddress().getPort(), internalKey);
	}

	@Test
	@DisplayName("파일을 본문 그대로 보내고, 읽은 값을 받는다 (내부 키 포함)")
	void read() {
		BusinessOcrResponse result = client("test-key").read(FILE, MediaType.APPLICATION_PDF);

		assertThat(result).isEqualTo(
				new BusinessOcrResponse("프루프랩스", "123-45-67890", "홍길동", "2020-01-05"));
		assertThat(path.get()).isEqualTo("/ocr/business-registration");
		assertThat(contentType.get()).isEqualTo("application/pdf");
		assertThat(body.get()).isEqualTo(FILE);
		assertThat(internalKey.get()).isEqualTo("test-key");
	}

	@Test
	@DisplayName("내부 키가 비어 있으면 헤더를 보내지 않는다")
	void noInternalKey() {
		client("").read(FILE, MediaType.IMAGE_PNG);
		assertThat(internalKey.get()).isNull();
		assertThat(contentType.get()).isEqualTo("image/png");
	}

	@Test
	@DisplayName("Python 오류(502) → 빈 결과")
	void serverError() {
		status = 502;
		responseBody = "{\"detail\":\"사업자등록증을 읽지 못했습니다.\"}";
		assertThat(client("").read(FILE, MediaType.APPLICATION_PDF)).isEqualTo(BusinessOcrResponse.empty());
	}

	@Test
	@DisplayName("Python 서버가 꺼져 있음 → 빈 결과")
	void connectionRefused() {
		BusinessOcrClient client = client("");
		server.stop(0);
		assertThat(client.read(FILE, MediaType.APPLICATION_PDF)).isEqualTo(BusinessOcrResponse.empty());
	}
}
