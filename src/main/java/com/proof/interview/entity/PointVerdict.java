package com.proof.interview.entity;

/** 핵심 포인트 하나의 판정과 점수 */
public enum PointVerdict {
    MET(1.0), /* 충족 */
    PARTIAL(0.5), /* 부분 */
    MISSING(0), /* 누락 */
    WRONG(0); /* 오류 */

    private final double score;

    PointVerdict(double score) {
        this.score = score;
    }

    public double getScore() {
        return score;
    }
}
