package com.proof.application.dto;

import java.time.LocalDateTime;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.proof.application.entity.Application;
import com.proof.application.entity.ApplicationStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor 
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApplicationDetailResponse {
    // 목록과 상세에서 공통으로 반환하는 정보
    private Long applicationId;
    private ApplicationStatus status;
    private LocalDateTime submittedAt;

    // 상세 조회에서 추가로 반환하는 정보
    private Long postingId;
    private String postingTitle;
    private Long applicantId;
    private String applicantName;
    private Long analysisId;

    public static ApplicationDetailResponse summary(Application application) {
        return ApplicationDetailResponse.builder()
                .applicationId(application.getId())
                .status(application.getStatus())
                .submittedAt(application.getSubmittedAt())
                .build();
    }

    public static ApplicationDetailResponse from(Application application) {
        ApplicationDetailResponse response = summary(application);
        response.setPostingId(application.getPosting().getId());
        response.setPostingTitle(application.getPosting().getTitle());
        response.setApplicantId(application.getUser().getId());
        response.setApplicantName(application.getUser().getName());
        response.setAnalysisId(application.getAnalysis().getId());
        return response;
    }
}
