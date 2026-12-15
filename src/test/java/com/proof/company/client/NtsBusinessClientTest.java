package com.proof.company.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** 국세청 진위확인 — 가짜 국세청 서버(JDK 내장 HttpServer)로 실제 HTTP 요청 · 응답을 확인한다 */
class NtsBusinessClientTest {

	/** + / = 가 들어간 키 — 주소에 넣을 때 인코딩이 빠지면 +가 공백으로 바뀐다 */
	private static final String KEY = "ab+c/d==";
	private static final LocalDate OPEN_DATE = LocalDate.of(2020, 1, 1);

	private static final String VALID_ACTIVE = """
			{"status_code":"OK","request_cnt":1,"valid_cnt":1,"data":[{"b_no":"1234567890","valid":"01",
			"request_param":{"b_no":"1234567890","start_dt":"20200101","p_nm":"홍길동","p_nm2":"","b_nm":""},
			"status":{"b_no":"1234567890","b_stt":"계속사업자","b_stt_cd":"01","tax_type":"부가가치세 일반과세자",
			"tax_type_cd":"01","end_dt":"","utcc_yn":"N"}}]}""";
	private static final String NOT_MATCHED = """
			{"status_code":"OK","request_cnt":1,"valid_cnt":0,"data":[{"b_no":"1234567890","valid":"02",
			"valid_msg":"확인할 수 없습니다."}]}""";
	private static final String VALID_CLOSED = VALID_ACTIVE.replace("\"b_stt_cd\":\"01\"", "\"b_stt_cd\":\"03\"");

	private HttpServer server;
	private final AtomicReference<String> query = new AtomicReference<>();
	private final AtomicReference<String> path = new AtomicReference<>();
	private final AtomicReference<String> body = new AtomicReference<>();
	private final AtomicReference<String> contentLength = new AtomicReference<>();
	private volatile int status = 200;
	private volatile String responseBody = VALID_ACTIVE;
	private volatile long delayMillis = 0;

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
		query.set(exchange.getRequestURI().getRawQuery());
		contentLength.set(exchange.getRequestHeaders().getFirst("Content-Length"));
		body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
		try {
			Thread.sleep(delayMillis);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
		exchange.sendResponseHeaders(status, bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private NtsBusinessClient client(String key) {
		return new NtsBusinessClient("http://127.0.0.1:" + server.getAddress().getPort() + "/v1", key);
	}

	@Test
	@DisplayName("일치 + 계속사업자 → VALID, 요청 형식(주소 · 키 · 본문)이 국세청 형식")
	void valid() {
		assertThat(client(KEY).validate("123-45-67890", " 홍길동 ", OPEN_DATE)).isEqualTo(NtsResult.VALID);

		assertThat(path.get()).isEqualTo("/v1/validate");
		String rawKey = query.get().substring("serviceKey=".length());
		assertThat(URLDecoder.decode(rawKey, StandardCharsets.UTF_8)).isEqualTo(KEY);   // +가 공백으로 안 바뀜
		assertThat(contentLength.get()).isNotNull();   // chunked가 아니라 길이를 알려 주고 보냄
		assertThat(body.get()).isEqualTo(
				"{\"businesses\":[{\"b_no\":\"1234567890\",\"start_dt\":\"20200101\",\"p_nm\":\"홍길동\"}]}");
	}

	@Test
	@DisplayName("공동대표 \"홍길동 외 1명\" → 국세청에는 \"홍길동\"만 보낸다")
	void otherRepresentatives() {
		client(KEY).validate("123-45-67890", "홍길동 외 1명", OPEN_DATE);
		assertThat(body.get()).contains("\"p_nm\":\"홍길동\"");

		assertThat(NtsBusinessClient.firstRepresentative("홍길동외2인")).isEqualTo("홍길동");
		assertThat(NtsBusinessClient.firstRepresentative(" 홍길동 외 12 명 ")).isEqualTo("홍길동");
		assertThat(NtsBusinessClient.firstRepresentative("외길동")).isEqualTo("외길동");   // 이름 속 '외'는 그대로
	}

	@Test
	@DisplayName("국세청 기록과 다름(valid 02) → INVALID")
	void notMatched() {
		responseBody = NOT_MATCHED;
		assertThat(client(KEY).validate("123-45-67890", "홍길동", OPEN_DATE)).isEqualTo(NtsResult.INVALID);
	}

	@Test
	@DisplayName("일치해도 폐업(b_stt_cd 03) → INVALID")
	void closed() {
		responseBody = VALID_CLOSED;
		assertThat(client(KEY).validate("123-45-67890", "홍길동", OPEN_DATE)).isEqualTo(NtsResult.INVALID);
	}

	@Test
	@DisplayName("국세청 서버 오류(500) → UNAVAILABLE")
	void serverError() {
		status = 500;
		responseBody = "{\"status_code\":\"INTERNAL_ERROR\"}";
		assertThat(client(KEY).validate("123-45-67890", "홍길동", OPEN_DATE)).isEqualTo(NtsResult.UNAVAILABLE);
	}

	@Test
	@DisplayName("인증키 오류 등 4xx → UNAVAILABLE (불일치가 아님)")
	void clientError() {
		status = 401;
		responseBody = "{\"code\":-4,\"msg\":\"등록되지 않은 인증키 입니다.\"}";
		assertThat(client(KEY).validate("123-45-67890", "홍길동", OPEN_DATE)).isEqualTo(NtsResult.UNAVAILABLE);
	}

	@Test
	@DisplayName("응답이 5초 넘게 없음 → UNAVAILABLE")
	void timeout() {
		delayMillis = 6_000;
		assertThat(client(KEY).validate("123-45-67890", "홍길동", OPEN_DATE)).isEqualTo(NtsResult.UNAVAILABLE);
	}

	@Test
	@DisplayName("국세청 서버에 연결 안 됨 → UNAVAILABLE")
	void connectionRefused() {
		NtsBusinessClient client = client(KEY);
		server.stop(0);
		assertThat(client.validate("123-45-67890", "홍길동", OPEN_DATE)).isEqualTo(NtsResult.UNAVAILABLE);
	}

	@Test
	@DisplayName("인증키가 없으면 국세청을 부르지 않고 UNAVAILABLE")
	void noKey() {
		assertThat(client("").validate("123-45-67890", "홍길동", OPEN_DATE)).isEqualTo(NtsResult.UNAVAILABLE);
		assertThat(path.get()).isNull();
	}
}
