package com.proof.support;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManagerFactory;

/**
 * DB 통합 테스트 공통 설정 — 모든 테스트가 같은 Spring 컨텍스트를 같이 쓴다 (schema.sql · 더미 3000세트를 한 번만 적재).
 * <p>DB는 환경 변수 DB_URL · DB_USERNAME · DB_PASSWORD로 지정 (예: 임시 MySQL 127.0.0.1:3399).
 * 각 테스트는 @Transactional이라 끝나면 저장한 데이터가 롤백된다.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@Transactional
public abstract class IntegrationTestSupport {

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
				+ " VALUES (?, ?, 'IT · 소프트웨어', 'companies/test/cert.pdf', ?, ?)", name, regNo, status, createdAt);
		return lastId();
	}

	/** 테스트용 회원을 넣고 id를 돌려준다 */
	protected long insertUser(String email, String name, String role, Long companyId, String companyRole) {
		jdbc.update("INSERT INTO users (email, password_hash, name, role, company_id, company_role)"
				+ " VALUES (?, 'test-hash', ?, ?, ?, ?)", email, name, role, companyId, companyRole);
		return lastId();
	}

	protected long lastId() {
		return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
	}
}
