package com.proof.posting.dto;

import com.proof.posting.entity.Requirement;
import com.proof.posting.entity.RequirementKind;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor 
public class RequirementResponse {
    private Long id;
    private RequirementKind kind;
    private String content;
    private String keyword;
    private String sourceText;

    // 공고 요건 한 건을 상세 조회 응답으로 변환한다.
    public static RequirementResponse from(Requirement requirement) {
        return RequirementResponse.builder()
                .id(requirement.getId())
                .kind(requirement.getKind())
                .content(requirement.getContent())
                .keyword(requirement.getKeyword())
                .sourceText(requirement.getSourceText())
                .build();
    }
}
