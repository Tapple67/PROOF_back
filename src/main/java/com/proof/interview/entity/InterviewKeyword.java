package com.proof.interview.entity;

/** 제출 자료에서 추출한 키워드 — source는 COVER_LETTER 또는 PORTFOLIO, sentence는 그 기술을 사용한 문장 */
public record InterviewKeyword(String keyword, String source, String sentence) {
}
