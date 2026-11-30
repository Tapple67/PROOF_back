package com.proof.company.controller;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.proof.company.dto.CompanyResponse;
import com.proof.company.service.CompanyService;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.PageResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class CompanyController {

	private final CompanyService companyService;

	/**
	 * ADM-03 기업 가입 신청 목록 (관리자)
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	@GetMapping("/api/v1/admin/companies")
	public ApiResponse<PageResponse<CompanyResponse>> list(
			@RequestParam(defaultValue = "PENDING") String status,
			@RequestParam(required = false) String keyword,
			@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
		return ApiResponse.ok(companyService.search(status, keyword, pageable));
	}
}
