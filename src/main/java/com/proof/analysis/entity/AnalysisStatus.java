package com.proof.analysis.entity;

/**
 * 코드값 ANALYSIS_STATUS — analyses.status
 */
public enum AnalysisStatus {

	/** 대기 중 */
	QUEUED,
	/** 분석 중 */
	RUNNING,
	/** 재시도 중 */
	RETRYING,
	/** 완료 */
	DONE,
	/** 실패 (3번 재시도 후) */
	FAILED
}
