package com.proof.recommendation.dto;

import java.math.BigDecimal;
import java.util.List;

// 추천 요청 ID와 매칭률 순으로 정렬된 공고를 반환한다.
public record RecommendationResponse(
        Long recommendationId,
        List<PostingMatch> results
) {
    public record PostingMatch(
            Long analysisId,
            Long postingId,
            Integer postingVersion,
            String title,
            String orgName,
            BigDecimal matchRate,
            Integer matchedCount,
            Integer evaluatedCount
    ) {
    }
}