package com.proof.notification.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.notification.dto.DeadlineNotifyResult;
import com.proof.notification.service.DeadlineNotifyService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class PushAdminController {

	private final DeadlineNotifyService deadlineNotifyService;

	/**
	 * 마감 알림 지금 한 번 실행 (관리자 · 시연 · 확인용) — 배치와 같은 일을 한다. 이미 보낸 건 다시 보내지 않는다
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	@PostMapping("/api/v1/admin/push/deadline-notify")
	public ApiResponse<DeadlineNotifyResult> runDeadlineNotify() {
		return ApiResponse.ok(deadlineNotifyService.notifyDeadlines());
	}
}
