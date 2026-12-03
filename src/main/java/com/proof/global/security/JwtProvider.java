package com.proof.global.security;

import com.proof.user.entity.UserRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Access Token(JWT) 발급 · 검증
 * <p>claim: sub(userId) · role · companyId(기업 담당자만) · iat · exp
 * <p>Payload는 누구나 읽을 수 있으므로(암호화 아님) 민감한 정보는 넣지 않는다.
 */
@Component
public class JwtProvider {

	// 직접 지은 claim 이름 (sub · iat · exp는 표준 항목이라 상수 불필요)
	private static final String CLAIM_ROLE = "role";
	private static final String CLAIM_COMPANY_ID = "companyId";

	// 서명 · 검증에 같은 키를 쓴다 (HMAC 대칭키)
	private final SecretKey key;
	private final long validitySeconds;
	private final long validityMillis;

	public JwtProvider(@Value("${jwt.secret}") String secret,
			@Value("${jwt.access-token-validity-seconds}") long validitySeconds) {
		// base64 글자 → 랜덤 바이트 → 키. 32바이트면 HS256, 짧으면 WeakKeyException으로 서버가 안 켜짐
		this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
		this.validitySeconds = validitySeconds;
		this.validityMillis = validitySeconds * 1000;
	}

	/** 로그인 응답의 expiresIn(초) */
	public long getAccessTokenValiditySeconds() {
		return validitySeconds;
	}

	/** 토큰 만들기 (로그인 · 재발급 성공 시) */
	public String createAccessToken(LoginUser user) {
		Date now = new Date();
		JwtBuilder builder = Jwts.builder()
				.subject(String.valueOf(user.userId()))  // sub는 문자열
				.claim(CLAIM_ROLE, user.role().name())   // enum → 이름 글자
				.issuedAt(now)
				.expiration(new Date(now.getTime() + validityMillis));
		// 기업 담당자만 넣는다 (개인 · 관리자는 항목 없음)
		if (user.companyId() != null) {
			builder.claim(CLAIM_COMPANY_ID, user.companyId());
		}
		return builder.signWith(key).compact();
	}

	/**
	 * 토큰 읽기 (요청마다 필터에서 호출)
	 * <p>서명이 다르면 SignatureException, 만료면 ExpiredJwtException, 형식 오류면 MalformedJwtException
	 * (모두 JwtException) — 잡지 않고 던져서 필터가 처리한다.
	 */
	public LoginUser parse(String token) {
		Claims claims = Jwts.parser()
				.verifyWith(key)          // 같은 키로 검증 + 이 키에 맞는 알고리즘만 허용
				.build()
				.parseSignedClaims(token) // 서명 → 만료 순으로 검사
				.getPayload();

		return new LoginUser(
				Long.valueOf(claims.getSubject()),
				UserRole.valueOf(claims.get(CLAIM_ROLE, String.class)),
				claims.get(CLAIM_COMPANY_ID, Long.class)); // 없으면 null, Long.class로 받아야 Integer 형변환 오류가 없음
	}
}
