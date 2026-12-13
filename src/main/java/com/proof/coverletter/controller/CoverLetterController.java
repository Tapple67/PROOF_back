package com.proof.coverletter.controller;

import com.proof.coverletter.dto.CoverLetterDto.CopyRequest;
import com.proof.coverletter.dto.CoverLetterDto.CreateRequest;
import com.proof.coverletter.dto.CoverLetterDto.Detail;
import com.proof.coverletter.dto.CoverLetterDto.RevisionRequest;
import com.proof.coverletter.dto.CoverLetterDto.Summary;
import com.proof.coverletter.service.CoverLetterFeedbackService;
import com.proof.coverletter.service.CoverLetterFeedbackService.Feedback;
import com.proof.coverletter.service.CoverLetterFeedbackService.ResumeFeedback;
import com.proof.coverletter.service.CoverLetterService;
import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cover-letters")
@PreAuthorize("hasRole('PERSONAL')")
@RequiredArgsConstructor
public class CoverLetterController {

    private final CoverLetterService service;
    private final CoverLetterFeedbackService feedbackService;

    @GetMapping
    public ApiResponse<List<Summary>> list(@AuthenticationPrincipal LoginUser user) {
        return ApiResponse.ok(service.list(user.userId()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Detail> create(
            @AuthenticationPrincipal LoginUser user,
            @Valid @RequestBody CreateRequest request) {
        return ApiResponse.ok(service.create(user.userId(), request));
    }

    // 버전 ID를 생략하면 최신 작성본을 조회한다.
    @GetMapping("/{documentId}")
    public ApiResponse<Detail> detail(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @RequestParam(name = "versionId", required = false) Long versionId) {
        return ApiResponse.ok(service.detail(user.userId(), documentId, versionId));
    }

    @PostMapping("/{documentId}/versions")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Detail> revise(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @Valid @RequestBody RevisionRequest request) {
        return ApiResponse.ok(service.revise(user.userId(), documentId, request));
    }

    // 선택한 작성본을 다른 공고용 새 자소서로 복사한다.
    @PostMapping("/{documentId}/versions/{versionId}/copy")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<Detail> copy(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @PathVariable("versionId") Long versionId,
            @Valid @RequestBody CopyRequest request) {
        return ApiResponse.ok(service.copy(user.userId(), documentId, versionId, request));
    }

    // 저장된 자소서 버전에서 선택한 문항의 보완점을 요청한다.
    @PostMapping("/{documentId}/versions/{versionId}/questions/{questionNo}/feedback")
    public ApiResponse<Feedback> feedback(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @PathVariable("versionId") Long versionId,
            @PathVariable("questionNo") Integer questionNo) {
        return ApiResponse.ok(
                feedbackService.review(user.userId(), documentId, versionId, questionNo));
    }

    // 선택한 이력서 버전에서 추출해 저장한 자기소개를 조회한다.
    @GetMapping("/resumes/{documentId}/versions/{versionId}/text")
    public ApiResponse<String> resumeText(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @PathVariable("versionId") Long versionId) {
        return ApiResponse.ok(
                feedbackService.resumeText(user.userId(), documentId, versionId));
    }

    // 선택한 공고의 요건을 기준으로 이력서 속 자기소개를 첨삭한다.
    @PostMapping("/resumes/{documentId}/versions/{versionId}/feedback")
    public ApiResponse<ResumeFeedback> resumeFeedback(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @PathVariable("versionId") Long versionId,
            @RequestParam("postingId") Long postingId) {
        return ApiResponse.ok(
                feedbackService.reviewResume(user.userId(), documentId, versionId, postingId));
    }
}