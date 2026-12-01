package com.proof.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignUpRequest(
        // 공백 금지
		@NotBlank @Email @Size(max = 255) String email,
		@NotBlank @Size(min = 8, max = 64) String password,
		@NotBlank @Size(max = 50) String name) {
}