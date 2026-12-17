package com.proof.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 가입 인증번호 확인 */
public record EmailCodeVerifyRequest(
		@NotBlank @Email @Size(max = 255) String email,
		@NotBlank @Pattern(regexp = "\\d{6}", message = "인증번호는 숫자 6자리입니다.") String code) {
}
