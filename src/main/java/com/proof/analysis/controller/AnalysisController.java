package com.proof.analysis.controller;

import com.proof.analysis.dto.AnalysisCreateRequest;
import com.proof.analysis.dto.AnalysisDetailResponse;
import com.proof.analysis.service.AnalysisService;
import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/analyses")
@PreAuthorize("hasRole('PERSONAL')")
@RequiredArgsConstructor
public class AnalysisController {

    private final AnalysisService analysisService;

    // 로그인한 개인 회원이 선택한 자료 버전으로 공고 비교를 요청한다.
    @PostMapping("/compare")
    public ApiResponse<AnalysisDetailResponse> compare(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody AnalysisCreateRequest request) {
        return ApiResponse.ok(analysisService.compare(me.userId(), request));
    }
}