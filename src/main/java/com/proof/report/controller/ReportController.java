package com.proof.report.controller;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.common.PageResponse;
import com.proof.report.dto.ReportResponse;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;
import com.proof.report.service.ReportService;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class ReportController {

	private final ReportService reportService;

	/**
	 * ADM-06 신고 목록 (관리자)
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 * 잘못된 status · targetType 값은 GlobalExceptionHandler가 400 VALIDATION_FAILED로 바꾼다.
	 */
	@GetMapping("/api/v1/admin/reports")
	public ApiResponse<PageResponse<ReportResponse>> list(
			@RequestParam(required = false) ReportStatus status,
			@RequestParam(required = false) ReportTarget targetType,
			@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
		return ApiResponse.ok(reportService.search(status, targetType, pageable));
	}
}
