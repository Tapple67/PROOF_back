package com.proof.application.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.application.dto.ApplicationDetailResponse;
import com.proof.application.dto.ApplicationStatusUpdateRequest;
import com.proof.application.dto.ApplicationSubmitRequest;
import com.proof.application.service.ApplicationService;
import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping("/api/a1")
@RequiredArgsConstructor 
public class ApplicationController {
    private final ApplicationService applicationService;

    // 지원자가 선택한 분석으로 해당 공고에 지원
    @PostMapping("/postings/{postingId}/applications")
    public ApiResponse<Long> submit(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId,
            @Valid @RequestBody ApplicationSubmitRequest request) {
        return ApiResponse.ok(applicationService.submit(me, postingId, request));
    }
    // 로그인한 지원자 본인의 지원 내역 조회
    @GetMapping("/my/applications")
    public ApiResponse<List<ApplicationDetailResponse>> myList(
            @AuthenticationPrincipal LoginUser me) {
        return ApiResponse.ok(applicationService.myList(me));
    }
    // 기업이 게시한 공고의 지원서 목록 조회
    @GetMapping("/postings/{postingId1}/applications")
    public ApiResponse<List<ApplicationDetailResponse>> list(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId1") Long postingId1) {
        return ApiResponse.ok(applicationService.list(me, postingId1));
    }
    // 기업의 공고에 제출된 지원서 상세 조회 및 요건별 근거 조회
    @GetMapping("/applications/{applicationId}")
    public ApiResponse<ApplicationDetailResponse> detail(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("applicationId") Long applicationId) {
        return ApiResponse.ok(applicationService.detail(me, applicationId)); 
    }
    // 기업 담당자의 자사 지원서 상태 변경
    @PostMapping("/applications/{applicationId}/status")
    public ApiResponse<Void> updateStatus(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("applicationId") Long applicationId,
            @Valid @RequestBody ApplicationStatusUpdateRequest request) {
        applicationService.updateStatus(me, applicationId, request);
        return ApiResponse.ok(null);
    }
}
