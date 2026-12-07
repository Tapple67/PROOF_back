package com.proof.company.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: companies
/**
 * 기업 — 기업 가입 신청과 관리자 승인 (C01, A02)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "companies")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Company {

	/** 기업 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 회사명 */
	@Column(name = "name", nullable = false, length = 100)
	private String name;

	/** 사업자등록번호 (조회·확인) */
	@Column(name = "business_reg_no", nullable = false, length = 20)
	private String businessRegNo;

	/** 업종 */
	@Column(name = "industry", length = 50)
	private String industry;

	/** 사업자등록증 파일 경로 (관리자 승인 심사) */
	@Column(name = "reg_cert_file_key", nullable = false, length = 500)
	private String regCertFileKey;

	/** 가입 승인 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "approval_status", nullable = false, length = 20)
	private ApprovalStatus approvalStatus = ApprovalStatus.PENDING;

	/** 처리 메모 (반려 사유) */
	@Column(name = "review_note", length = 500)
	private String reviewNote;

	/** 승인·반려 일시 */
	@Column(name = "reviewed_at")
	private LocalDateTime reviewedAt;

	/** 신청 일시 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	/** 기업 가입 신청 — 항상 승인 대기(PENDING)로 만든다. regCertFileKey는 FileStorage.save가 돌려준 값 */
	public static Company createPending(String name, String businessRegNo, String industry, String regCertFileKey) {
		Company company = new Company();
		company.name = name;
		company.businessRegNo = businessRegNo;
		company.industry = industry;
		company.regCertFileKey = regCertFileKey;
		company.approvalStatus = ApprovalStatus.PENDING;   // 가입 신청은 항상 승인 대기
		return company;
	}

	/** 관리자 승인 — PENDING인지는 서비스에서 확인한다 */
	public void approve() {
		this.approvalStatus = ApprovalStatus.APPROVED;
		this.reviewNote = null;
		this.reviewedAt = LocalDateTime.now();
	}

	/** 관리자 반려 — 사유는 담당자가 로그인 후 본다 */
	public void reject(String reviewNote) {
		this.approvalStatus = ApprovalStatus.REJECTED;
		this.reviewNote = reviewNote;
		this.reviewedAt = LocalDateTime.now();
	}
}
