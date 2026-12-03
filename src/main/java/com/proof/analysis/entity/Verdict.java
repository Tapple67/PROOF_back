package com.proof.analysis.entity;

/**
 * 코드값 VERDICT — requirement_results.verdict
 */
public enum Verdict {

	/** 충족 — 원문과 출처가 연결됨 */
	CONFIRMED,
	/** 보완 필요 — 기록은 있지만 설명이 부족 */
	NEEDS_IMPROVEMENT,
	/** 누락 — 선택한 자료에서 찾지 못함 */
	NOT_FOUND
}
