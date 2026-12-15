package com.proof.company.controller;

import org.springframework.core.io.Resource;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.proof.company.dto.BusinessOcrResponse;
import com.proof.company.dto.BusinessVerifyRequest;
import com.proof.company.dto.BusinessVerifyResponse;
import com.proof.company.dto.CompanyRegisterRequest;
import com.proof.company.dto.CompanyRegisterResponse;
import com.proof.company.dto.CompanyResponse;
import com.proof.company.dto.CompanyReviewRequest;
import com.proof.company.dto.CompanyReviewResponse;
import com.proof.company.dto.RegCertFile;
import com.proof.company.service.CompanyService;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class CompanyController {

	private final CompanyService companyService;

	/**
	 * 기업 회원가입 — 사업자등록증 파일이 있어서 multipart/form-data로 받는다
	 * <p>로그인 전에 하므로 /api/v1/auth/** (permitAll) 아래에 둔다.
	 */
	@PostMapping(value = "/api/v1/auth/signup/company", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public ApiResponse<CompanyRegisterResponse> register(@Valid @ModelAttribute CompanyRegisterRequest request) {
		return ApiResponse.ok(companyService.register(request));
	}

	/**
	 * 사업자등록증 읽기 — 파일을 고르면 회사명 · 사업자번호 · 대표자명 · 개업일자를 채워 준다 (AI가 읽음)
	 * <p>로그인 전에 하므로 /api/v1/auth/** (permitAll) 아래에 둔다. 못 읽어도 200 (빈 값)
	 */
	@PostMapping(value = "/api/v1/auth/signup/company/ocr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public ApiResponse<BusinessOcrResponse> readRegCert(@RequestParam(name = "regCertFile") MultipartFile regCertFile) {
		return ApiResponse.ok(companyService.readRegCert(regCertFile));
	}

	/**
	 * 사업자 진위확인 — 가입 전에 국세청 기록과 맞는지 미리 본다
	 * <p>로그인 전에 하므로 /api/v1/auth/** (permitAll) 아래에 둔다. 불일치도 200 (결과값으로 알려 줌)
	 */
	@PostMapping("/api/v1/auth/signup/company/verify")
	public ApiResponse<BusinessVerifyResponse> verify(@Valid @RequestBody BusinessVerifyRequest request) {
		return ApiResponse.ok(companyService.verify(request));
	}

	/**
	 * 기업 가입 신청 목록 (관리자)
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	@GetMapping("/api/v1/admin/companies")
	public ApiResponse<PageResponse<CompanyResponse>> list(
			@RequestParam(name = "status",defaultValue = "PENDING") String status,
			@RequestParam(name = "keyword",required = false) String keyword,
			@PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
		return ApiResponse.ok(companyService.search(status, keyword, pageable));
	}

	/**
	 * 사업자등록증 보기 (관리자) — JSON이 아니라 파일 내용을 그대로 보낸다
	 * <p>inline: 브라우저가 내려받지 않고 바로 연다. 관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	@GetMapping("/api/v1/admin/companies/{companyId}/reg-cert")
	public ResponseEntity<Resource> regCert(@PathVariable(name = "companyId") Long companyId) {
		RegCertFile file = companyService.getRegCert(companyId);
		ContentDisposition disposition = ContentDisposition.inline().filename(file.fileName()).build();
		return ResponseEntity.ok()
				.contentType(file.mediaType())
				.header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
				.body(file.resource());
	}

	/**
	 * 기업 승인·반려 (관리자)
	 * <p>관리자 권한 검사는 보안 설정(/api/v1/admin/** → ADMIN)에서 한다.
	 */
	@PatchMapping("/api/v1/admin/companies/{companyId}/approval")
	public ApiResponse<CompanyReviewResponse> review(
			@PathVariable("companyId") Long companyId,
			@Valid @RequestBody CompanyReviewRequest request) {
		return ApiResponse.ok(companyService.review(companyId, request));
	}
}
