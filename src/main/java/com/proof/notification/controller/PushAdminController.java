package com.proof.notification.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.notification.dto.AdminPushRequest;
import com.proof.notification.dto.AdminPushResult;
import com.proof.notification.dto.DeadlineNotifyResult;
import com.proof.notification.service.AdminPushService;
import com.proof.notification.service.DeadlineNotifyService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PushAdminController {

	private final DeadlineNotifyService deadlineNotifyService;
	private final AdminPushService adminPushService;

	/**
	 * 마감 알림 지금 한 번 실행 (관리자 · 시연 · 확인용) — 배치와 같은 일을 한다. 이미 보낸 건 다시 보내지 않는다
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	@PostMapping("/api/v1/admin/push/deadline-notify")
	public ApiResponse<DeadlineNotifyResult> runDeadlineNotify() {
		return ApiResponse.ok(deadlineNotifyService.notifyDeadlines());
	}

	/** 관리자 푸시 보내기 — 받는 사람(전체 · 이탈 위험 회원 · 고른 회원)에게 제목 · 본문을 보낸다 */
	@PostMapping("/api/v1/admin/push/send")
	public ApiResponse<AdminPushResult> send(@Valid @RequestBody AdminPushRequest request) {
		return ApiResponse.ok(adminPushService.send(request));
	}

	/** 푸시 화면 안내용 — 앱 기기를 등록한 회원 수 */
	@GetMapping("/api/v1/admin/push/summary")
	public ApiResponse<Map<String, Long>> summary() {
		return ApiResponse.ok(Map.of("usersWithToken", adminPushService.countUsersWithToken()));
	}
}
