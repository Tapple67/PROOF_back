package com.proof.company.dto;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

/**
 * 기업 회원가입 요청 — 파일이 있어서 JSON이 아니라 multipart/form-data로 받는다 (@ModelAttribute)
 * <p>형식 검사만 여기서 하고, 비밀번호 규칙 · 파일 형식 · 중복은 서비스에서 검사한다.
 */
public record CompanyRegisterRequest(
		// 담당자 계정
		@NotBlank @Email @Size(max = 255) String email,
		@NotBlank @Size(min = 8, max = 64) String password,
		@NotBlank @Size(max = 50) String name,

		// 회사 정보
		@NotBlank @Size(max = 100) String companyName,
		@NotBlank @Pattern(regexp = "\\d{3}-\\d{2}-\\d{5}", message = "사업자등록번호는 123-45-67890 형식이어야 합니다.")
		String businessRegNo,
		@Size(max = 50) String industry,   // 선택

		// 국세청 진위확인 — 사업자등록증에 적힌 대표자명 · 개업일자 (2020-01-01 형식)
		@NotBlank @Size(max = 50) String representativeName,
		@NotNull @PastOrPresent @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate openDate,

		@NotNull(message = "사업자등록증 파일은 필수입니다.") MultipartFile regCertFile) {
}
