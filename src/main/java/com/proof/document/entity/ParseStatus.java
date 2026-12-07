package com.proof.document.entity;

/** 코드값 PARSE_STATUS — document_versions.parse_status */
public enum ParseStatus {

    /** 처리 대기 */
    PENDING,

    /** 추출 완료 (분석에 사용 가능) */
    DONE,

    /** 실패 */
    FAILED
}