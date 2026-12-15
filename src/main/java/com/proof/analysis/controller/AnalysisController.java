package com.proof.analysis.controller;

import com.proof.analysis.dto.AnalysisCreateRequest;
import com.proof.analysis.dto.AnalysisDetailResponse;
import com.proof.analysis.dto.PostingMatchResponse;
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

    // 기존 비교 화면에서 요건별 후보 문단과 유사도를 조회한다.
    @PostMapping("/compare")
    public ApiResponse<AnalysisDetailResponse> compare(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody AnalysisCreateRequest request) {
        return ApiResponse.ok(analysisService.compare(me.userId(), request));
    }

    // 같은 자료 선택으로 공고 전체 매칭률과 요건별 판정을 계산한다.
    @PostMapping("/match")
    public ApiResponse<PostingMatchResponse> match(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody AnalysisCreateRequest request) {
        return ApiResponse.ok(analysisService.match(me.userId(), request));
    }
}