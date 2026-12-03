package com.proof.global.security;

import com.proof.user.entity.UserRole;
import java.util.Objects;

/**
 * 로그인 사용자 정보 — 모든 Controller에서 {@code @AuthenticationPrincipal LoginUser me}로 받는다 (명세 3-4)
 * <p>JWT claim의 sub(userId) · role · companyId(기업 담당자만)로 만든다.
 */
public record LoginUser(Long userId, UserRole role, Long companyId) {

	/** 자기 기업 데이터인지 */
	public boolean isCompanyOf(Long companyId) {
		return role == UserRole.COMPANY && Objects.equals(this.companyId, companyId);
	}
}
