package com.proof.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import com.proof.company.client.NtsBusinessClient;
import com.proof.company.client.NtsResult;
import com.proof.support.IntegrationTestSupport;

/** 기업 가입 + 국세청 진위확인 — 국세청은 가짜(Mock)로 바꿔 결과별 동작만 본다 */
@TestPropertySource(properties = "file.upload-dir=build/test-uploads")
class CompanyRegisterTest extends IntegrationTestSupport {

	private static final String REG_NO = "999-99-99999";   // 더미 데이터에 없는 번호
	private static final LocalDate OPEN_DATE = LocalDate.of(2020, 1, 1);

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private NtsBusinessClient ntsBusinessClient;

	private void ntsReturns(NtsResult result) {
		given(ntsBusinessClient.validate(eq(REG_NO), any(), eq(OPEN_DATE))).willReturn(result);
	}

	private MockMultipartHttpServletRequestBuilder signup() {
		return signup("홍길동", "2020-01-01");
	}

	private MockMultipartHttpServletRequestBuilder signup(String representativeName, String openDate) {
		return multipart("/api/v1/auth/signup/company")
				.file(new MockMultipartFile("regCertFile", "cert.pdf", "application/pdf", "%PDF-1.4 test".getBytes()))
				.param("email", "nts-test@example.com")
				.param("password", "Test1234!")
				.param("name", "김담당")
				.param("companyName", "국세청테스트")
				.param("businessRegNo", REG_NO)
				.param("representativeName", representativeName)
				.param("openDate", openDate);
	}

	private long companyCount() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM companies WHERE business_reg_no = ?", Long.class, REG_NO);
	}

	@Test
	@DisplayName("국세청 일치 → 바로 승인(APPROVED)")
	void valid() throws Exception {
		ntsReturns(NtsResult.VALID);
		mockMvc.perform(signup())
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"));
	}

	@Test
	@DisplayName("국세청 장애 → 가입은 되고 승인 대기(PENDING)")
	void unavailable() throws Exception {
		ntsReturns(NtsResult.UNAVAILABLE);
		mockMvc.perform(signup())
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.approvalStatus").value("PENDING"));
	}

	@Test
	@DisplayName("국세청 불일치 → 400, 회사가 만들어지지 않음")
	void invalid() throws Exception {
		ntsReturns(NtsResult.INVALID);
		mockMvc.perform(signup())
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("BUSINESS_NOT_VERIFIED"));
		assertThat(companyCount()).isZero();
	}

	@Test
	@DisplayName("대표자명이 비었거나 개업일자가 미래면 400 (국세청을 부르기 전)")
	void missingFields() throws Exception {
		mockMvc.perform(signup("", "2999-01-01"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));
	}

	@Test
	@DisplayName("사업자 확인 버튼 — 로그인 없이 결과를 200으로 받는다")
	void verify() throws Exception {
		ntsReturns(NtsResult.INVALID);
		mockMvc.perform(post("/api/v1/auth/signup/company/verify")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"businessRegNo\":\"" + REG_NO + "\",\"representativeName\":\"홍길동\",\"openDate\":\"2020-01-01\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.result").value("INVALID"));
	}

	@Test
	@DisplayName("사업자 확인 — 형식이 틀리면 400")
	void verifyValidation() throws Exception {
		mockMvc.perform(post("/api/v1/auth/signup/company/verify")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"businessRegNo\":\"1234567890\",\"representativeName\":\"\",\"openDate\":\"2020-01-01\"}"))
				.andExpect(status().isBadRequest());
	}
}
