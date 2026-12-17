package com.proof.posting.dto;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.util.StringUtils;

import com.proof.posting.entity.Posting;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PostingDetailResponse {
    // 목록과 상세에서 공통으로 사용하는 정보
    private Long id;
    private String title;
    private String orgName;
    private String jobCategory;
    private String careerLevel;
    private String employmentType;
    private String location;
    private LocalDateTime closeAt;

    // 구직자 공고 목록과 상세에서만 채운다.
    private Long applicantCount;

    // 공고 상세에서 사용하는 정보
    private String description;
    private String keywords;
    private String sourceUrl;
    private Integer currentVersion;
    private List<RequirementResponse> requirements;

    // 화면에서 공고 첨부 여부와 표시 형식을 확인하는 정보
    private boolean hasOriginalFile;
    private String originalFileName;
    private String originalFileContentType;

    public static PostingDetailResponse from(Posting posting) {
        return PostingDetailResponse.builder()
                .id(posting.getId())
                .title(posting.getTitle())
                .orgName(posting.getOrgName())
                .jobCategory(posting.getJobCategory())
                .careerLevel(posting.getCareerLevel())
                .employmentType(posting.getEmploymentType())
                .location(posting.getLocation())
                .closeAt(posting.getCloseAt())
                .hasOriginalFile(StringUtils.hasText(posting.getOriginalFileKey()))
                .build();
    }

    public static PostingDetailResponse from(
            Posting posting, List<RequirementResponse> requirements) {
        PostingDetailResponse response = from(posting);
        response.setDescription(posting.getDescription());
        response.setKeywords(posting.getKeywords());
        response.setSourceUrl(posting.getSourceUrl());
        response.setCurrentVersion(posting.getCurrentVersion());
        response.setRequirements(requirements);
        response.setOriginalFileName(posting.getOriginalFileName());
        response.setOriginalFileContentType(posting.getOriginalFileContentType());
        return response;
    }
}