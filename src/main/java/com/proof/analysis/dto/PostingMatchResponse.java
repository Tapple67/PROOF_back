package com.proof.analysis.dto;

import java.math.BigDecimal;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.proof.analysis.dto.AnalysisDetailResponse.SelectedVersion;
import com.proof.analysis.entity.Verdict;
import com.proof.posting.entity.RequirementKind;

// 선택한 공고와 자료의 매칭률 및 요건별 판정을 반환한다.
public record PostingMatchResponse(
        Long analysisId,
        Long postingId,
        Integer postingVersion,
        BigDecimal matchRate,
        Integer matchedCount,
        Integer evaluatedCount,
        List<SelectedVersion> selectedVersions,
        List<RequirementMatch> results
) {
    // Python 응답은 snake_case로 받고, 화면에는 camelCase로 반환한다.
    public record RequirementMatch(
            @JsonAlias("requirement_id") Long requirementId,
            RequirementKind kind,
            String content,
            Verdict verdict,
            @JsonAlias("chunk_id") Long chunkId,
            @JsonAlias("version_id") Long versionId,
            String quote
    ) {
    }
}