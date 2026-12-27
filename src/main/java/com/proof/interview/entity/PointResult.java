package com.proof.interview.entity;

/** 핵심 포인트 하나의 채점 결과 — quote는 근거가 된 답변 문장, note는 부족한 이유 */
public record PointResult(String point, PointVerdict verdict, String quote, String note) {
}
