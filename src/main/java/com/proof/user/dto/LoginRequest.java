package com.proof.user.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        // 공백만 막아둠
		@NotBlank String email,
		@NotBlank String password) {
}