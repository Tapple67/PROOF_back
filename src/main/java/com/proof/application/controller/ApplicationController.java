package com.proof.application.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
}
