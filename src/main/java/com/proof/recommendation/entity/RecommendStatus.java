package com.proof.recommendation.entity;

/**
 * 코드값 RECOMMEND_STATUS — recommendations.status
 */
public enum RecommendStatus {

	/** 공고 찾는 중 */
	SEARCHING,
	/** 매칭률 계산 중 */
	SCORING,
	/** 완료 */
	DONE,
	/** 실패 */
	FAILED
}
