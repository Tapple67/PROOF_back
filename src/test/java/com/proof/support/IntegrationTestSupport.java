package com.proof.support;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.proof.global.security.JwtProvider;
import com.proof.global.security.LoginUser;
import com.proof.user.entity.UserRole;

import jakarta.persistence.EntityManagerFactory;

/**
 * DB 통합 테스트 공통 설정 — 모든 테스트가 같은 Spring 컨텍스트를 같이 쓴다 (pgSchema.sql · 더미 3000세트를 한 번만 적재).
 * <p>DB는 환경 변수 DB_URL · DB_USERNAME · DB_PASSWORD로 지정 (예: 임시 PostgreSQL jdbc:postgresql://127.0.0.1:5433/proof).
 * 각 테스트는 @Transactional이라 끝나면 저장한 데이터가 롤백된다.
 */
@SpringBootTest(properties = {"spring.jpa.properties.hibernate.generate_statistics=true",
		"jwt.secret=" + IntegrationTestSupport.TEST_JWT_SECRET,
		// 테스트는 더미 데이터만 쓴다 (로컬 테스트 계정 · 승인 대기 기업이 건수 검사에 섞이지 않게)
		"spring.sql.init.data-locations=classpath:db/dummy-data-3000-test.sql"})
@AutoConfigureMockMvc
@Transactional
public abstract class IntegrationTestSupport {

	/** 테스트 전용 JWT 키 ("test-secret-key-for-proof-32byte"의 base64) — 각자의 application-local.properties 키와 상관없이 테스트가 돈다 */
	public static final String TEST_JWT_SECRET = "dGVzdC1zZWNyZXQta2V5LWZvci1wcm9vZi0zMmJ5dGU=";

	/** 더미 데이터 기준 계정: 개인 1, 기업 담당자 3001(기업 1), 관리자 6001 */
	protected static final long PERSONAL_ID = 1L, COMPANY_USER_ID = 3001L, COMPANY_ID = 1L, ADMIN_ID = 6001L;

	@Autowired
	protected JwtProvider jwtProvider;

	@Autowired
	protected JdbcTemplate jdbc;

	@Autowired
	private EntityManagerFactory emf;

	/** 실행한 SQL 수를 세기 시작 (N+1 확인용) */
	protected Statistics startCountingQueries() {
		Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
		stats.clear();
		return stats;
	}

	/** 테스트용 기업을 넣고 id를 돌려준다 */
	protected long insertCompany(String name, String regNo, String status, String createdAt) {
		jdbc.update("INSERT INTO companies (name, business_reg_no, industry, reg_cert_file_key, approval_status, created_at)"
				+ " VALUES (?, ?, 'IT · 소프트웨어', 'companies/test/cert.pdf', ?, CAST(? AS TIMESTAMP))", name, regNo, status, createdAt);
		return lastId();
	}

	/** 테스트용 회원을 넣고 id를 돌려준다 */
	protected long insertUser(String email, String name, String role, Long companyId, String companyRole) {
		jdbc.update("INSERT INTO users (email, password_hash, name, role, company_id, company_role)"
				+ " VALUES (?, 'test-hash', ?, ?, ?, ?)", email, name, role, companyId, companyRole);
		return lastId();
	}

	/** 방금 INSERT로 만들어진 id (같은 트랜잭션 = 같은 연결이라 안전하다) */
	protected long lastId() {
		return jdbc.queryForObject("SELECT LASTVAL()", Long.class);
	}

	/** Authorization 헤더 값 ("Bearer " + Access Token) */
	protected String bearer(long userId, UserRole role, Long companyId) {
		return "Bearer " + jwtProvider.createAccessToken(new LoginUser(userId, role, companyId));
	}

	protected String personalToken() {
		return bearer(PERSONAL_ID, UserRole.PERSONAL, null);
	}

	protected String companyToken() {
		return bearer(COMPANY_USER_ID, UserRole.COMPANY, COMPANY_ID);
	}

	protected String adminToken() {
		return bearer(ADMIN_ID, UserRole.ADMIN, null);
	}
}
