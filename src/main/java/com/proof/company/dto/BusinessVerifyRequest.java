package com.proof.company.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 사업자 진위확인 요청 (가입 화면의 "사업자 확인" 버튼). openDate는 2020-01-01 형식 */
public record BusinessVerifyRequest(
		@NotBlank @Pattern(regexp = "\\d{3}-\\d{2}-\\d{5}", message = "사업자등록번호는 123-45-67890 형식이어야 합니다.")
		String businessRegNo,
		@NotBlank @Size(max = 50) String representativeName,
		@NotNull @PastOrPresent LocalDate openDate) {
}
