package com.proof.analysis.entity;

/**
 * 코드값 ANALYSIS_STEP — analyses.current_step
 */
public enum AnalysisStep {

	/** 대기열 */
	QUEUE,
	/** 공고 요건 정리 */
	EXTRACT,
	/** 근거 찾기 */
	RETRIEVE,
	/** 피드백 만들기 */
	FEEDBACK,
	/** 완료 */
	DONE
}
