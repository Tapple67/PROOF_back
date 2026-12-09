package com.proof.application.dto;

import java.time.LocalDateTime;
import java.util.List;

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
    // 지원서 목록과 상세에서 공통으로 사용하는 정보
    private Long applicationId;
    private ApplicationStatus status;
    private LocalDateTime submittedAt;

    // 지원서 상세에서 사용하는 정보
    private Long postingId;
    private String postingTitle;
    private Long applicantId;
    private String applicantName;
    private Long analysisId;
    private List<RequirementReview> requirementResults;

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

    // 요건 한 건의 판정과 근거 목록
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RequirementReview {
        private Long requirementId;
        private String content;
        private String verdict;
        private List<EvidenceItem> evidences;
    }

    // 판정에 사용된 근거 한 건
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EvidenceItem {
        private Long evidenceId;
        private String sourceType;
        private String quote;
    }
}
