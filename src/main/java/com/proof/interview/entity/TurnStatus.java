package com.proof.interview.entity;

public enum TurnStatus {
    WAITING, /* 답변 전 */
    ANSWERED, /* 답변 제출, 채점 전 */
    DONE /* 채점 끝 (채점에 실패하면 결과 없이 넘어감) */
}
