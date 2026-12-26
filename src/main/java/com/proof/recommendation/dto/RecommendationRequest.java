package com.proof.recommendation.dto;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

// 추천에 사용할 문서 버전 ID와, 더 추천받을 때 제외할 이미 보여준 공고 ID를 받는다.
public record RecommendationRequest(
        @NotEmpty(message = "추천에 사용할 자료를 하나 이상 골라 주세요.")
        List<@NotNull @Positive Long> documentVersionIds,

        List<@NotNull @Positive Long> excludePostingIds
) {
    public RecommendationRequest {
        excludePostingIds = excludePostingIds == null ? List.of() : excludePostingIds;
    }
}