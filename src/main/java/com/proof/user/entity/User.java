package com.proof.user.entity;

import com.proof.company.entity.Company;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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

	/** 비밀번호 해시(BCrypt) — 소셜로 가입한 회원은 null */
	@Column(name = "password_hash", length = 255)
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

	public static User createPersonal(String email, String passwordHash, String name) {
		User user = new User();           // 클래스 안이라 PROTECTED 생성자를 쓸 수 있음
		user.email = email;               // 같은 클래스라 private 필드에 바로 넣을 수 있음
		user.passwordHash = passwordHash;
		user.name = name;
		user.role = UserRole.PERSONAL;    // 개인 가입은 항상 PERSONAL로 고정
		return user;
	}

	/** 소셜 가입 — 비밀번호 없는 개인 회원 */
	public static User createSocial(String email, String name) {
		return createPersonal(email, null, name);
	}

	/** 기업 가입 신청자 계정 — 회사를 처음 등록한 사람은 인사 담당(HR) */
	public static User createCompanyMember(String email, String passwordHash, String name, Company company) {
		User user = new User();
		user.email = email;
		user.passwordHash = passwordHash;
		user.name = name;
		user.role = UserRole.COMPANY;        // 기업 담당자
		user.company = company;              // 소속 기업 연결
		user.companyRole = CompanyRole.HR;   // 실무 담당자를 초대할 수 있는 역할
		return user;
	}
}
