package com.proof.posting.entity;

/**
 * 코드값 COLLECT_SOURCE — postings.collect_source
 */
public enum CollectSource {

	/** 기업 직접 등록 */
	MANUAL,
	/** 고용24 API 수집 */
	WORK24,
	/** [2차] 관리자 엑셀 일괄 업로드 */
	BULK
}
