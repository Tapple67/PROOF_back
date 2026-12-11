package com.proof.analysis.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

// 비교할 공고와 사용자가 선택한 문서 버전 ID를 받는다.
public record AnalysisCreateRequest(
        @NotNull(message = "비교할 공고를 선택해 주세요.")
        @Positive(message = "공고 ID는 1 이상이어야 해요.")
        Long postingId,

        @NotEmpty(message = "비교할 자료 버전을 하나 이상 선택해 주세요.")
        List<
                @NotNull(message = "자료 버전 ID가 비어 있어요.")
                @Positive(message = "자료 버전 ID는 1 이상이어야 해요.")
                Long> documentVersionIds
) {
}