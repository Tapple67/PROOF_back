package com.proof.recommendation.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.recommendation.dto.RecommendationRequest;
import com.proof.recommendation.dto.RecommendationResponse;
import com.proof.recommendation.service.RecommendationService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/recommendations")
@PreAuthorize("hasRole('PERSONAL')")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    // 로그인한 개인 회원이 선택한 자료로 공고를 추천받는다.
    @PostMapping
    public ApiResponse<RecommendationResponse> recommend(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody RecommendationRequest request) {
        return ApiResponse.ok(recommendationService.recommend(me.userId(), request));
    }
}