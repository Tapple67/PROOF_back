package com.proof.posting.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor 
public class WorkPostingData {
    // 고용24 공고를 식별하는 외부 공고 ID
    private String externalId;
    // 기존 공고와 비교할 수집값
    private String orgName;
    private String title;
    private String jobCategory;
    private String careerLevel;
    private String employmentType;
    private String location;
    private String keywords;
    private String description;
    private LocalDateTime closeAt;
    private String sourceUrl;
}
