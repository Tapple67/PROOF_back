package com.proof.interview.entity;

public enum InterviewStatus {
    PREPARING, /* 질문 만드는 중 */
    IN_PROGRESS, /* 질문과 답변 진행 중 */
    FINISHING, /* 최종 피드백 만드는 중 */
    COMPLETED, /* 결과 확인 가능 */
    CANCELED, /* 답변 없이 그만둠 */
    FAILED /* 질문을 만들지 못함 */
}
