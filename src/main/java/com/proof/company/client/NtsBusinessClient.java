package com.proof.company.client;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.DefaultUriBuilderFactory;

/**
 * 국세청 사업자등록정보 진위확인 (공공데이터포털)
 * <p>사업자번호 · 대표자명 · 개업일자를 보내면 국세청 기록과 맞는지 알려 준다.
 * <p>불일치(INVALID)와 장애(UNAVAILABLE)를 나눠서 돌려준다 — 불일치면 가입을 막고, 장애면 승인 대기로 받는다.
 */
@Component
public class NtsBusinessClient {

	private static final Logger log = LoggerFactory.getLogger(NtsBusinessClient.class);

	/** 국세청이 쓰는 날짜 형식 (예: 20200101) */
	private static final DateTimeFormatter NTS_DATE = DateTimeFormatter.BASIC_ISO_DATE;
	/** valid: 01 = 확인됨, 02 = 확인할 수 없음 */
	private static final String VALID = "01";
	/** b_stt_cd: 01 = 계속사업자, 02 = 휴업, 03 = 폐업 */
	private static final String ACTIVE = "01";
	/** 공동대표 등록증의 "홍길동 외 1명" — 국세청은 대표자 한 명의 이름만 받는다 */
	private static final Pattern OTHER_REPRESENTATIVES = Pattern.compile("\\s*외\\s*\\d+\\s*[명인]\\s*$");

	private final RestClient restClient;
	private final String serviceKey;

	public NtsBusinessClient(@Value("${nts.base-url}") String baseUrl,
			@Value("${nts.service-key:}") String serviceKey) {
		// 국세청이 응답하지 않을 때 가입 화면이 오래 멈추지 않게 시간 제한을 둔다
		SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
		requestFactory.setConnectTimeout(3_000);
		requestFactory.setReadTimeout(5_000);

		// 인증키의 + / = 를 주소에 그대로 넣으면 국세청이 +를 공백으로 읽는다 → {변수}로 넣는 값은 전부 인코딩
		DefaultUriBuilderFactory uriFactory = new DefaultUriBuilderFactory(baseUrl);
		uriFactory.setEncodingMode(DefaultUriBuilderFactory.EncodingMode.VALUES_ONLY);

		this.restClient = RestClient.builder()
				// 본문을 다 만든 뒤 Content-Length를 붙여 보낸다 (없으면 chunked로 나가 못 읽는 서버가 있음)
				.requestFactory(new BufferingClientHttpRequestFactory(requestFactory))
				.uriBuilderFactory(uriFactory)
				.build();
		this.serviceKey = serviceKey;
	}

	/**
	 * 진위확인
	 *
	 * @param businessRegNo      사업자번호 (하이픈이 있어도 됨)
	 * @param representativeName 대표자명
	 * @param openDate           개업일자
	 */
	public NtsResult validate(String businessRegNo, String representativeName, LocalDate openDate) {
		if (!StringUtils.hasText(serviceKey)) {
			log.warn("국세청 인증키(NTS_SERVICE_KEY)가 없어 진위확인을 건너뜀");
			return NtsResult.UNAVAILABLE;
		}

		ValidateRequest body = new ValidateRequest(List.of(new Business(
				businessRegNo.replace("-", ""), openDate.format(NTS_DATE), firstRepresentative(representativeName))));

		try {
			ValidateResponse response = restClient.post()
					.uri("/validate?serviceKey={key}", serviceKey)   // {key} 자리에 넣는 값은 + / = 까지 인코딩된다
					.contentType(MediaType.APPLICATION_JSON)
					.body(body)
					.retrieve()   // 4xx · 5xx면 RestClientException
					.body(ValidateResponse.class);
			return toResult(response);
		} catch (RestClientException e) {
			// 연결 실패 · 시간 초과 · 서버 오류 · 응답 형식 오류 — 키 값이 로그에 남지 않게 메시지만
			log.warn("국세청 진위확인 실패: {}", e.getClass().getSimpleName());
			return NtsResult.UNAVAILABLE;
		}
	}

	/** "홍길동 외 1명" → "홍길동" (뒤에 붙은 "외 N명 · 외 N인"만 뺀다) */
	static String firstRepresentative(String representativeName) {
		return OTHER_REPRESENTATIVES.matcher(representativeName.trim()).replaceFirst("");
	}

	private static NtsResult toResult(ValidateResponse response) {
		if (response == null || response.data() == null || response.data().isEmpty()) {
			return NtsResult.UNAVAILABLE;   // 정상 응답이라면 요청한 1건이 꼭 들어 있다
		}
		Result result = response.data().get(0);
		boolean matched = VALID.equals(result.valid());
		boolean active = result.status() != null && ACTIVE.equals(result.status().b_stt_cd());
		return matched && active ? NtsResult.VALID : NtsResult.INVALID;
	}

	// 국세청 요청 · 응답 JSON — 필드 이름이 국세청 형식(b_no 등)이라 그대로 둔다

	private record ValidateRequest(List<Business> businesses) {
	}

	private record Business(String b_no, String start_dt, String p_nm) {
	}

	private record ValidateResponse(List<Result> data) {
	}

	private record Result(String valid, Status status) {
	}

	private record Status(String b_stt_cd) {
	}
}
