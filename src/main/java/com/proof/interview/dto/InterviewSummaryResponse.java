package com.proof.interview.dto;

import java.time.LocalDateTime;

import com.proof.interview.entity.InterviewStatus;
import com.proof.interview.entity.MockInterview;

/** 내 모의 면접 목록 한 줄 */
public record InterviewSummaryResponse(
        Long interviewId, Long applicationId, String postingTitle, InterviewStatus status,
        LocalDateTime createdAt, LocalDateTime finishedAt) {

    public static InterviewSummaryResponse from(MockInterview interview) {
        return new InterviewSummaryResponse(
                interview.getId(), interview.getApplication().getId(),
                interview.getApplication().getPosting().getTitle(), interview.getStatus(),
                interview.getCreatedAt(), interview.getFinishedAt());
    }
}
