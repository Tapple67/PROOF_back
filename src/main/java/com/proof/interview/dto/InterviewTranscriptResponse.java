package com.proof.interview.dto;

/** 녹음한 답변을 받아쓴 글. 말소리가 없으면 빈 글이다. 아직 답변으로 제출된 것은 아니다. */
public record InterviewTranscriptResponse(String text) {
}
