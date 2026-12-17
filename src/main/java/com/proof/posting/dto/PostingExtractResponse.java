package com.proof.posting.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PostingExtractResponse {

    // 공고 등록 화면의 칸 이름과 같고, 파일에서 읽지 못한 항목은 null이다.
    private String title;
    private String jobCategory;
    private String careerLevel;
    private String employmentType;
    private String location;
    private String sourceUrl;

    // datetime-local 칸에 바로 넣는 YYYY-MM-DDTHH:MM:SS 문자열
    private String closeAt;

    // 쉼표로 이은 키워드 문자열
    private String keywords;

    // 파일에 적힌 공고 본문 원문
    private String description;
}
