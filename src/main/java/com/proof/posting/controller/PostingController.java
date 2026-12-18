package com.proof.posting.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.PostingExtractResponse;
import com.proof.posting.dto.PostingUpdateRequest;
import com.proof.posting.service.PostingOriginalService;
import com.proof.posting.service.PostingOriginalService.OriginalFile;
import com.proof.posting.service.PostingService;
import com.proof.posting.service.PostingService.CompanyPostingDetail;
import com.proof.posting.service.PostingService.CompanyPostingRow;
import com.proof.posting.service.PostingService.CompanyPostingSummary;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PostingController {

    private final PostingService postingService;
    private final PostingOriginalService postingOriginalService;

    // 기존 JSON 요청으로 텍스트 공고를 등록한다.
    @PostMapping(value = "/postings", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<Long> create(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody PostingCreateRequest request) {
        return ApiResponse.ok(postingService.create(me, request));
    }

    // 승인된 기업의 공고 정보와 첨부 파일을 받아 등록한다.
    @PostMapping(value = "/company/postings",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Long> createWithAttachment(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestPart("posting") PostingCreateRequest request,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ApiResponse.ok(postingService.create(me, request, file));
    }

    // 게시 중이면서 마감되지 않은 공고를 검색·필터·정렬하여 페이지별로 조회한다.
    // 공고 파일을 저장하지 않고 읽어 등록 화면에 채울 칸별 값과 본문을 돌려준다.
    @PostMapping(value = "/company/postings/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<PostingExtractResponse> extract(
            @AuthenticationPrincipal LoginUser me,
            @RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(postingService.extract(me, file));
    }

    // 개인 회원의 게시 중인 공고 목록을 조회한다.
    @GetMapping("/postings1")
    public ApiResponse<PagedModel<PostingDetailResponse>> list(
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "keyword", defaultValue = "") String keyword,
            @RequestParam(name = "jobCategory", defaultValue = "") String jobCategory,
            @RequestParam(name = "careerLevel", defaultValue = "") String careerLevel,
            @RequestParam(name = "employmentType", defaultValue = "") String employmentType,
            @RequestParam(name = "sort", defaultValue = "LATEST") String sort) {
        return ApiResponse.ok(new PagedModel<>(postingService.list(
                page, size, keyword, jobCategory, careerLevel, employmentType, sort)));
    }

    @GetMapping("/postings1/{postingId}")
    public ApiResponse<PostingDetailResponse> detail(
            @PathVariable("postingId") Long postingId) {
        return ApiResponse.ok(postingService.detail(postingId));
    }

    // 지원자 화면에서 게시 중인 공고의 PDF 또는 이미지를 불러온다.
    @GetMapping("/postings1/{postingId}/original")
    public ResponseEntity<Resource> original(
            @PathVariable("postingId") Long postingId) {
        return inlineFile(postingOriginalService.getPublishedOriginal(postingId));
    }

    // 기업 회원의 자사 공고를 검색·필터·정렬하여 페이지별로 조회한다.
    @GetMapping(value = "/company/postings", params = "page")
    public ApiResponse<PagedModel<CompanyPostingRow>> listForCompany(
            @AuthenticationPrincipal LoginUser me,
            @RequestParam(name = "page") int page,
            @RequestParam(name = "size", defaultValue = "10") int size,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", defaultValue = "ALL") String status,
            @RequestParam(name = "sort", defaultValue = "LATEST") String sort) {
        return ApiResponse.ok(new PagedModel<>(
                postingService.listForCompany(me, page, size, keyword, status, sort)));
    }

    // 지원자 목록에서 선택할 자사 공고를 조회한다.
    @GetMapping(value = "/company/postings", params = "!page")
    public ApiResponse<List<CompanyPostingSummary>> listForCompany(
            @AuthenticationPrincipal LoginUser me) {
        return ApiResponse.ok(postingService.listForCompany(me));
    }

    @GetMapping("/company/postings/{postingId}")
    public ApiResponse<CompanyPostingDetail> detailForCompany(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        return ApiResponse.ok(postingService.detailForCompany(me, postingId));
    }

    // 기업 화면에서 자사 임시저장 공고의 원본도 확인할 수 있다.
    @GetMapping("/company/postings/{postingId}/original")
    public ResponseEntity<Resource> originalForCompany(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        return inlineFile(
                postingOriginalService.getCompanyOriginal(me, postingId));
    }

    @PutMapping(
            value = "/postings2/{postingId}",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<Long> update(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId,
            @Valid @RequestBody PostingUpdateRequest request) {
        return ApiResponse.ok(postingService.update(me, postingId, request));
    }

    @PutMapping(
            value = "/company/postings/{postingId}",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Long> updateWithAttachment(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId,
            @Valid @RequestPart("posting") PostingUpdateRequest request,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return ApiResponse.ok(
                postingService.update(me, postingId, request, file));
    }

    // 기업이 게시 중인 공고를 마감한다.
    @PostMapping("/company/postings/{postingId}/close")
    public ApiResponse<Void> close(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        postingService.close(me, postingId);
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/postings3/{postingId}")
    public ApiResponse<Void> delete(
            @AuthenticationPrincipal LoginUser me,
            @PathVariable("postingId") Long postingId) {
        postingService.delete(me, postingId);
        return ApiResponse.ok(null);
    }

    private ResponseEntity<Resource> inlineFile(OriginalFile file) {
        ContentDisposition disposition = ContentDisposition.inline()
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(file.contentType())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }
}