package com.proof.posting.entity;

/** 코드값 POSTING_ANALYSIS_STATUS — postings.analysis_status (분석을 요청한 적 없는 공고는 NULL) */
public enum PostingAnalysisStatus {

    /** 분석 중 */
    PENDING,

    /** 요건 추출 완료 */
    DONE,

    /** 실패 */
    FAILED
}
