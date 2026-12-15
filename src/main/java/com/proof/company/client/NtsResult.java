package com.proof.company.client;

/** 국세청 사업자 진위확인 결과 */
public enum NtsResult {
	/** 번호 · 대표자명 · 개업일자가 맞고 계속사업자 */
	VALID,
	/** 국세청이 정상 응답했는데 맞지 않음 (또는 휴업 · 폐업) */
	INVALID,
	/** 국세청에 물어보지 못함 (키 없음 · 응답 없음 · 서버 오류) */
	UNAVAILABLE
}
