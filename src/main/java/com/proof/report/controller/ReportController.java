package com.proof.report.controller;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.common.PageResponse;
import com.proof.global.security.LoginUser;
import com.proof.report.dto.ReportCreateRequest;
import com.proof.report.dto.ReportCreateResponse;
import com.proof.report.dto.ReportHandleRequest;
import com.proof.report.dto.ReportHandleResponse;
import com.proof.report.dto.ReportResponse;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;
import com.proof.report.service.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class ReportController {

	private final ReportService reportService;

	/**
	 * 공고 · 분석 결과 신고 (로그인한 사용자)
	 * <p>/api/v1/reports는 보안 설정의 anyRequest().authenticated()에 걸려 로그인만 확인한다.
	 */
	@PostMapping("/api/v1/reports")
	@ResponseStatus(HttpStatus.CREATED)
	public ApiResponse<ReportCreateResponse> create(
			@AuthenticationPrincipal LoginUser me,
			@Valid @RequestBody ReportCreateRequest request) {
		return ApiResponse.ok(reportService.create(me.userId(), request));
	}

	/**
	 * 신고 처리 (관리자)
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	@PatchMapping("/api/v1/admin/reports/{reportId}")
	public ApiResponse<ReportHandleResponse> handle(
			@PathVariable(name = "reportId") Long reportId,
			@Valid @RequestBody ReportHandleRequest request) {
		return ApiResponse.ok(reportService.handle(reportId, request));
	}

	/**
	 * 신고 목록 (관리자)
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 * 잘못된 status · targetType 값은 GlobalExceptionHandler가 400 VALIDATION_FAILED로 바꾼다.
	 */
	@GetMapping("/api/v1/admin/reports")
	public ApiResponse<PageResponse<ReportResponse>> list(
			@RequestParam(name = "status", required = false) ReportStatus status,
			@RequestParam(name = "targetType", required = false) ReportTarget targetType,
			@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
		return ApiResponse.ok(reportService.search(status, targetType, pageable));
	}
}
