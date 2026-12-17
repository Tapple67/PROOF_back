package com.proof.experience.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 코드값 NODE_FIELD — experience_spaces.field_type
 */
@Getter
@RequiredArgsConstructor
public enum NodeField {

	/** 설명 */
	DESCRIPTION("설명"),
	/** 사용 스킬 */
	SKILLS("사용 스킬"),
	/** 내 역할 */
	ROLE("내 역할"),
	/** 문제 해결 */
	PROBLEM_SOLVING("문제 해결"),
	/** 성과 */
	RESULT("성과"),
	/** 사용자가 추가한 항목 */
	CUSTOM("직접 추가");

	/** 세부 내용 노드의 기본 제목 */
	private final String label;
}
