package com.proof.notification.dto;

import com.proof.notification.entity.PushPlatform;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 기기 토큰 등록 · 갱신 요청 (JSON) — Flutter 앱이 로그인 직후, FCM 토큰이 바뀔 때 보낸다
 */
public record PushTokenRegisterRequest(
		@NotBlank @Size(max = 255) String token,   // FCM 기기 토큰 (DB VARCHAR(255))
		@NotNull PushPlatform platform) {          // ANDROID 또는 IOS
}
