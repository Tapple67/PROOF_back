package com.proof.global.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.proof.user.entity.UserRole;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** Spring 없이 JwtProvider만 실행 (DB 불필요) */
class JwtProviderTest {

	// 테스트 전용 키: 32바이트 문자열을 base64로 인코딩한 값 (실제 서버 키 아님)
	static final String SECRET = Base64.getEncoder()
			.encodeToString("test-secret-key-for-proof-32byte".getBytes(StandardCharsets.UTF_8));

	JwtProvider provider = new JwtProvider(SECRET, 1800);

	@Test
	void 만들고_읽으면_같은_사람() {
		String token = provider.createAccessToken(new LoginUser(1L, UserRole.PERSONAL, null));
		System.out.println("발급한 토큰: " + token); // jwt.io에 붙이면 Payload가 그대로 보인다

		LoginUser me = provider.parse(token);
		assertEquals(1L, me.userId());
		assertEquals(UserRole.PERSONAL, me.role());
		assertNull(me.companyId());
	}

	@Test
	void 기업_담당자는_companyId도_담긴다() {
		String token = provider.createAccessToken(new LoginUser(3001L, UserRole.COMPANY, 1L));

		LoginUser me = provider.parse(token);
		assertEquals(UserRole.COMPANY, me.role());
		assertEquals(1L, me.companyId());
	}

	@Test
	void 내용을_바꾸면_서명이_안_맞는다() {
		String[] parts = provider.createAccessToken(new LoginUser(1L, UserRole.PERSONAL, null)).split("\\.");
		String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
		String forged = payload.replace("PERSONAL", "ADMIN"); // 관리자로 위조 시도
		parts[1] = Base64.getUrlEncoder().withoutPadding().encodeToString(forged.getBytes(StandardCharsets.UTF_8));

		String fake = String.join(".", parts); // 서명(parts[2])은 원래 것 그대로
		assertThrows(SignatureException.class, () -> provider.parse(fake));
	}

	@Test
	void 만료되면_예외() {
		JwtProvider expired = new JwtProvider(SECRET, -1); // 만료 시각이 이미 지남
		String token = expired.createAccessToken(new LoginUser(1L, UserRole.PERSONAL, null));

		assertThrows(ExpiredJwtException.class, () -> provider.parse(token));
	}
}
