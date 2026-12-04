package com.proof.posting.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.service.PostingService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping("/api/v1")
@RequiredArgsConstructor 
public class PostingController {
     private final PostingService postingService;

    // 로그인한 담당자의 등록 요청을 처리하고 생성된 공고 ID를 반환
    @PostMapping("/postings")
    public ApiResponse<Long> create(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody PostingCreateRequest request) {
        return ApiResponse.ok(postingService.create(me, request));
    }
}
