package com.proof.posting.dto;

import java.time.LocalDateTime;
import java.util.List;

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

    // 상세 조회에서 반환하는 본문, 채용 조건, 현재 버전의 요건
    private String description;
    private String jobCategory;
    private String careerLevel;
    private String employmentType;
    private String location;
    private String keywords;
    private String sourceUrl;
    private LocalDateTime closeAt;
    private Integer currentVersion;
    private List<RequirementResponse> requirements;

    // 기존 목록 조회에서 사용
    public static PostingDetailResponse from(Posting posting) {
        return PostingDetailResponse.builder()
                .id(posting.getId())
                .title(posting.getTitle())
                .orgName(posting.getOrgName())
                .build();
    }

    // 상세 조회에서는 공통 정보에 본문과 요건을 추가
    public static PostingDetailResponse from(Posting posting, List<RequirementResponse> requirements) {
        PostingDetailResponse response = from(posting);
        response.setDescription(posting.getDescription());
        response.setJobCategory(posting.getJobCategory());
        response.setCareerLevel(posting.getCareerLevel());
        response.setEmploymentType(posting.getEmploymentType());
        response.setLocation(posting.getLocation());
        response.setKeywords(posting.getKeywords());
        response.setSourceUrl(posting.getSourceUrl());
        response.setCloseAt(posting.getCloseAt());
        response.setCurrentVersion(posting.getCurrentVersion());
        response.setRequirements(requirements);
        return response;
    }
}
