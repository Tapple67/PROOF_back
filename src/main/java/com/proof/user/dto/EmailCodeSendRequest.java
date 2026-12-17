package com.proof.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 가입 인증번호 보내기 */
public record EmailCodeSendRequest(
		@NotBlank @Email @Size(max = 255) String email) {
}
