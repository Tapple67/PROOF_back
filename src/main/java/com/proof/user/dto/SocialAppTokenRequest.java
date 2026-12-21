package com.proof.user.dto;

import jakarta.validation.constraints.NotBlank;

/** 앱 소셜 로그인 — 앱 주소로 받은 1회용 코드 */
public record SocialAppTokenRequest(@NotBlank String code) {
}
