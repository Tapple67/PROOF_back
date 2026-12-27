package com.proof.interview.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record InterviewCreateRequest(
        @NotNull(message = "지원 내역을 선택해 주세요.") Long applicationId,
        @Min(value = 1, message = "질문은 1개 이상이어야 합니다.")
        @Max(value = 10, message = "질문은 10개까지 만들 수 있습니다.") Integer questionCount) {
}
