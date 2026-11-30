package com.proof.posting.entity;

/**
 * 코드값 REQUIREMENT_KIND — requirements.kind
 */
public enum RequirementKind {

	/** 필수 요건 (채용) */
	REQUIRED,
	/** 우대 요건 (채용) */
	PREFERRED,
	/** 담당 업무 (채용) */
	DUTY,
	/** 인재상 키워드 (매칭률에는 안 들어감, 자소서 첨삭에 사용) */
	TALENT
}
