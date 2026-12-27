package com.proof.recommendation.dto;

import java.math.BigDecimal;
import java.util.List;

// 추천 요청 ID와 매칭률 순으로 정렬된 공고, 더 추천받을 공고가 있는지를 반환한다.
public record RecommendationResponse(
        Long recommendationId,
        List<PostingMatch> results,
        boolean hasMore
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