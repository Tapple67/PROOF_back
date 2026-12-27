package com.proof.interview.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 빈 답변은 '모르겠어요'로 처리한다 */
public record InterviewAnswerRequest(
        @NotNull(message = "답변을 보내 주세요.")
        @Size(max = 5000, message = "답변은 5,000자까지 보낼 수 있습니다.") String answer) {
}
