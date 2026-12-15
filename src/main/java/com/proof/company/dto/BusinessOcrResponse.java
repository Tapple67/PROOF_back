package com.proof.company.dto;

/**
 * 사업자등록증 읽기 결과 — 가입 화면의 칸을 미리 채우는 데만 쓴다 (사용자가 확인 · 수정한 뒤 국세청 진위확인)
 * <p>못 읽은 항목은 null. 읽기 자체가 실패해도 오류 대신 모두 null로 준다 (사용자가 직접 입력하면 되므로)
 *
 * @param openDate 2020-01-05 형식
 */
public record BusinessOcrResponse(
		String companyName, String businessRegNo, String representativeName, String openDate) {

	public static BusinessOcrResponse empty() {
		return new BusinessOcrResponse(null, null, null, null);
	}
}
