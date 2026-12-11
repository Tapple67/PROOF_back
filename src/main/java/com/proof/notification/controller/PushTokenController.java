package com.proof.notification.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.notification.dto.PushTokenRegisterRequest;
import com.proof.notification.dto.PushTokenRegisterResponse;
import com.proof.notification.service.PushTokenService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 푸시 기기 토큰 (Flutter 앱) — 개인 회원만 (보안 설정 /api/v1/push-tokens/** → PERSONAL)
 */
@RestController
@RequiredArgsConstructor
public class PushTokenController {

	private final PushTokenService pushTokenService;

	/** 기기 토큰 등록 · 갱신 — 새로 만들면 201, 이미 있던 토큰을 갱신하면 200 */
	@PostMapping("/api/v1/push-tokens")
	public ResponseEntity<ApiResponse<PushTokenRegisterResponse>> register(
			@AuthenticationPrincipal LoginUser me,
			@Valid @RequestBody PushTokenRegisterRequest request) {
		PushTokenRegisterResponse result = pushTokenService.register(me.userId(), request);
		HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
		return ResponseEntity.status(status).body(ApiResponse.ok(result));
	}

	/** 기기 토큰 삭제 — 없는 토큰이어도 204 */
	@DeleteMapping("/api/v1/push-tokens/{token}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void delete(@AuthenticationPrincipal LoginUser me, @PathVariable(name = "token") String token) {
		pushTokenService.delete(me.userId(), token);
	}
}
