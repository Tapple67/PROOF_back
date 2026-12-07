package com.proof.posting.controller;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.service.BookmarkService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/b1")
@RequiredArgsConstructor 
public class BookmarkController {
    private final BookmarkService bookmarkService;

    // 로그인 회원의 관심 목록에 저장
    @PostMapping("/{postingId}")
    public ApiResponse<Void> save(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        bookmarkService.save(me, postingId);
        return ApiResponse.ok(null);
    }
    // 관심 공고 조회
    @GetMapping("/book")
    public ApiResponse<List<PostingDetailResponse>> list(
            @AuthenticationPrincipal LoginUser me) {
        return ApiResponse.ok(bookmarkService.list(me));
    }
    // 관심 공고 삭제
    @DeleteMapping("/{postingId1}")
    public ApiResponse<Void> remove(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId1") Long postingId) {
        bookmarkService.remove(me, postingId);
        return ApiResponse.ok(null);
    }
}
