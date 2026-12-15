package com.proof.company.dto;

import com.proof.company.client.NtsResult;

/**
 * 사업자 진위확인 결과 — 불일치도 오류가 아니라 결과라서 200으로 준다
 * <p>VALID: 가입하면 바로 승인 / INVALID: 가입 불가 / UNAVAILABLE: 가입은 되고 관리자 승인 대기
 */
public record BusinessVerifyResponse(NtsResult result) {
}
