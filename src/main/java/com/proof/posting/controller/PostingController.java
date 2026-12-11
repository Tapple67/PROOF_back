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
import com.proof.posting.service.PostingService.CompanyPostingDetail;
import com.proof.posting.service.PostingService.CompanyPostingSummary;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PostingController {

    private final PostingService postingService;

    // 로그인한 기업 담당자가 공고를 등록하고 생성된 공고 ID를 받는다.
    @PostMapping("/postings")
    public ApiResponse<Long> create(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody PostingCreateRequest request) {
        return ApiResponse.ok(postingService.create(me, request));
    }

    // 게시 중인 공고 목록을 조회한다.
    @GetMapping("/postings1")
    public ApiResponse<List<PostingDetailResponse>> list() {
        return ApiResponse.ok(postingService.list());
    }

    // 게시 중인 공고의 본문과 현재 버전의 요건을 조회한다.
    @GetMapping("/postings1/{postingId}")
    public ApiResponse<PostingDetailResponse> detail(
            @PathVariable("postingId") Long postingId) {
        return ApiResponse.ok(postingService.detail(postingId));
    }

    // 로그인한 기업의 공고 목록을 조회하며 임시 저장 공고도 포함한다.
    @GetMapping("/company/postings")
    public ApiResponse<List<CompanyPostingSummary>> listForCompany(
            @AuthenticationPrincipal LoginUser me) {
        return ApiResponse.ok(postingService.listForCompany(me));
    }

    // 로그인한 기업이 소유한 공고의 상세와 현재 게시 상태를 조회한다.
    @GetMapping("/company/postings/{postingId}")
    public ApiResponse<CompanyPostingDetail> detailForCompany(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        return ApiResponse.ok(postingService.detailForCompany(me, postingId));
    }

    // 기업 담당자가 자사 공고의 내용을 수정한다.
    @PutMapping("/postings2/{postingId}")
    public ApiResponse<Long> update(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId,
            @Valid @RequestBody PostingUpdateRequest request) {
        return ApiResponse.ok(postingService.update(me, postingId, request));
    }

    // 기업 담당자가 자사 공고를 삭제한다.
    @DeleteMapping("/postings3/{postingId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        postingService.delete(me, postingId);
        return ApiResponse.ok(null);
    }
}