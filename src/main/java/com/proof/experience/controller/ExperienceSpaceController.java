package com.proof.experience.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.experience.dto.ExperienceResponse;
import com.proof.experience.service.ExperienceSpaceService;
import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/experiences")
@RequiredArgsConstructor
public class ExperienceSpaceController {

    private final ExperienceSpaceService experienceSpaceService;

    // 내 경험 공간의 모든 노드를 조회한다.
    @GetMapping
    public ApiResponse<List<ExperienceResponse>> list(@AuthenticationPrincipal LoginUser me) {
        return ApiResponse.ok(experienceSpaceService.list(me.userId()));
    }

    // 자료 하나를 경험별로 정리해 가져온다.
    @PostMapping("/documents/{documentId}")
    public ApiResponse<List<ExperienceResponse>> importDocument(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("documentId") Long documentId) {
        return ApiResponse.ok(experienceSpaceService.importDocument(me.userId(), documentId));
    }
}
