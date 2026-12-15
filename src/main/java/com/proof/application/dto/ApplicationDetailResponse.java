package com.proof.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.proof.application.entity.Application;
import com.proof.application.entity.ApplicationStatus;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingStatus;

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

    // 공고 및 지원자 정보
    private Long postingId;
    private String postingTitle;
    private String orgName;
    private PostingStatus postingStatus;
    private Long applicantId;
    private String applicantName;

    // 제출 당시 분석 결과와 요건별 근거
    private Long analysisId;
    private BigDecimal matchRate;
    private Integer matched;
    private Integer evaluated;
    private List<String> notFound;
    private List<RequirementReview> requirementResults;

    // 공고별 지원자 정보와 제출 당시 분석 결과를 DTO로 변환
    public static ApplicationDetailResponse summary(Application application) {
        return ApplicationDetailResponse.builder()
                .applicationId(application.getId())
                .applicantId(application.getUser().getId())
                .applicantName(application.getUser().getName())
                .status(application.getStatus())
                .submittedAt(application.getSubmittedAt())
                .matchRate(application.getAnalysis().getMatchRate())
                .matched(application.getAnalysis().getMatchedCount())
                .evaluated(application.getAnalysis().getEvaluatedCount())
                .build();
    }

    // 지원자 본인의 지원 내역에 필요한 공고 정보와 제출 당시 매칭률을 DTO로 변환
    public static ApplicationDetailResponse mine(Application application) {
        Posting posting = application.getPosting();

        return ApplicationDetailResponse.builder()
                .applicationId(application.getId())
                .postingId(posting.getId())
                .postingTitle(posting.getTitle())
                .orgName(posting.getOrgName())
                .postingStatus(posting.getStatus())
                .status(application.getStatus())
                .submittedAt(application.getSubmittedAt())
                .matchRate(application.getAnalysis().getMatchRate())
                .matched(application.getAnalysis().getMatchedCount())
                .evaluated(application.getAnalysis().getEvaluatedCount())
                .build();
    }

    // 지원서 상세에 필요한 공고 정보와 분석 ID를 추가
    public static ApplicationDetailResponse from(Application application) {
        ApplicationDetailResponse response = summary(application);

        response.setPostingId(application.getPosting().getId());
        response.setPostingTitle(application.getPosting().getTitle());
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

    // 요건별 근거 정보
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EvidenceItem {
        private Long evidenceId;
        private String sourceType;
        private String quote;
    }
}
