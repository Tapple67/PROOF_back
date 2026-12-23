package com.proof.application.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.application.service.ApplicationService;
import com.proof.global.common.ApiResponse;

import lombok.RequiredArgsConstructor;

/**
 * 지원 관리자 API — 관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
 */
@RestController
@RequiredArgsConstructor
public class ApplicationAdminController {

    private final ApplicationService applicationService;

    /** 대시보드 '전체 지원' — 지금까지 제출된 지원 수 */
    @GetMapping("/api/v1/admin/applications/summary")
    public ApiResponse<Map<String, Long>> summary() {
        return ApiResponse.ok(Map.of("total", applicationService.countAll()));
    }
}
