package com.proof.posting.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.PostingUpdateRequest;
import com.proof.posting.service.PostingService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping("/api/v1")
@RequiredArgsConstructor 
public class PostingController {
    private final PostingService postingService;

    // 로그인한 담당자의 등록 요청을 처리하고 생성된 공고 ID를 반환(공고 등록)
    @PostMapping("/postings")
    public ApiResponse<Long> create(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody PostingCreateRequest request) {
        return ApiResponse.ok(postingService.create(me, request));
    }
    // 공고 목록 조회
    @GetMapping("/postings1")
    public ApiResponse<List<PostingDetailResponse>> list() {
        return ApiResponse.ok(postingService.list());
    }
    // 공고 상세 조회
    @GetMapping("/postings1/{postingId}")
    public ApiResponse<PostingDetailResponse> detail(@PathVariable("postingId") Long postingId) {
        return ApiResponse.ok(postingService.detail(postingId));
    }
    // 공고 수정
    @PutMapping("/postings2/{postingId}")
    public ApiResponse<Long> update(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId,
            @Valid @RequestBody PostingUpdateRequest request) {
        return ApiResponse.ok(postingService.update(me, postingId, request));
    }
    // 공고 삭제
    @DeleteMapping("/postings3/{postingId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        postingService.delete(me, postingId);
        return ApiResponse.ok(null);
    }
}
