package com.proof.global.security;

import java.util.Optional;

/**
 * Refresh Token 저장소 — 토큰 → 회원 번호
 * <p>1차는 서버 메모리(InMemoryRefreshTokenStore). Redis로 바꿀 때는 이 인터페이스의 구현만 새로 만든다.
 */
public interface RefreshTokenStore {

	/** 새 Refresh Token을 만들어 저장하고 돌려준다 (로그인 · 재발급) */
	String issue(Long userId);

	/**
	 * 토큰을 꺼내면서 지운다 (재발급 — 한 번 쓴 토큰은 다시 못 씀)
	 *
	 * @return 회원 번호. 없거나 만료면 빈 값
	 */
	Optional<Long> consume(String token);

	/** 토큰을 지운다 (로그아웃). 없어도 오류 아님 */
	void delete(String token);

	/** 쿠키 Max-Age(초) */
	long getValiditySeconds();
}
