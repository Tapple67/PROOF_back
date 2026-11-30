package com.proof.user.entity;

import com.proof.company.entity.Company;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: users
/**
 * 회원 — 개인·기업 담당자·관리자 계정 (P01, C01)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

	/** 회원 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 로그인 이메일 (기업은 회사 이메일) */
	@Column(name = "email", nullable = false, length = 255)
	private String email;

	/** 비밀번호 해시(BCrypt) */
	@Column(name = "password_hash", nullable = false, length = 255)
	private String passwordHash;

	/** 이름 */
	@Column(name = "name", nullable = false, length = 50)
	private String name;

	/** 역할 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "role", nullable = false, length = 20)
	private UserRole role;

	/** 기업 담당자의 소속 기업 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "company_id")
	private Company company;

	/** 기업 내 역할 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "company_role", length = 20)
	private CompanyRole companyRole;

	/** 가입 일시 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;
}
