package com.proof.coverletter.controller;

import com.proof.coverletter.service.CoverLetterFeedbackService;
import com.proof.coverletter.service.CoverLetterFeedbackService.ResumeFeedback;
import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cover-letters")
@PreAuthorize("hasRole('PERSONAL')")
@RequiredArgsConstructor
public class CoverLetterController {

    private final CoverLetterFeedbackService feedbackService;

    // 선택한 이력서 버전에서 추출해 저장한 자기소개를 조회한다.
    @GetMapping("/resumes/{documentId}/versions/{versionId}/text")
    public ApiResponse<String> resumeText(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @PathVariable("versionId") Long versionId) {
        return ApiResponse.ok(
                feedbackService.resumeText(user.userId(), documentId, versionId));
    }

    // 같은 이력서 버전과 공고로 저장해 둔 첨삭 결과를 조회한다. 없으면 data가 null이다.
    @GetMapping("/resumes/{documentId}/versions/{versionId}/feedback")
    public ApiResponse<ResumeFeedback> savedFeedback(
            @AuthenticationPrincipal LoginUser user,
            @PathVariable("documentId") Long documentId,
            @PathVariable("versionId") Long versionId,
            @RequestParam("postingId") Long postingId) {
        return ApiResponse.ok(
                feedbackService.savedFeedback(user.userId(), documentId, versionId, postingId));
    }

    // 선택한 공고의 요건을 기준으로 이력서 속 자기소개를 첨삭하고 결과를 저장한다.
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