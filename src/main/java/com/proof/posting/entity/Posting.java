package com.proof.posting.entity;

import com.proof.company.entity.Company;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: postings
/**
 * 공고 — 채용 공고. 기업 직접 등록(C03) 또는 고용24 수집 (P09, P10)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "postings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Posting {

	/** 공고 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 플랫폼 가입 기업 (직접 등록한 채용 공고만. 수집 공고는 NULL) */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "company_id")
	private Company company;

	/** 표시용 기업·기관명 (수집 공고 포함) */
	@Column(name = "org_name", nullable = false, length = 100)
	private String orgName;

	/** 등록 경로 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "collect_source", nullable = false, length = 20)
	private CollectSource collectSource = CollectSource.MANUAL;

	/** 수집 API 원본 공고 ID */
	@Column(name = "external_id", length = 100)
	private String externalId;

	/** 공고명 */
	@Column(name = "title", nullable = false, length = 200)
	private String title;

	/** 직무 (예: 백엔드) */
	@Column(name = "job_category", length = 50)
	private String jobCategory;

	/** 경력 (예: 신입) */
	@Column(name = "career_level", length = 20)
	private String careerLevel;

	/** 고용 형태 (예: 정규직) */
	@Column(name = "employment_type", length = 20)
	private String employmentType;

	/** 근무지 (예: 서울 성수) */
	@Column(name = "location", length = 100)
	private String location;

	/** 핵심 기술 키워드 (예: Spring Boot, JPA, Docker) */
	@Column(name = "keywords", length = 500)
	private String keywords;

	/** 공고 본문 (요건 분석 대상) */
	@Column(name = "description", nullable = false, columnDefinition = "TEXT")
	private String description;

	/** 공고문 원본 파일 경로 (S3). 기업이 PDF로 올린 공고나 수집 공고의 첨부 파일 (원문 보기·요건 분해 입력) */
	@Column(name = "original_file_key", length = 500)
	private String originalFileKey;

	/** 원문·공식 접수처 링크 */
	@Column(name = "source_url", length = 500)
	private String sourceUrl;

	/** 마감 일시 (D-day, 마감 알림) */
	@Column(name = "close_at")
	private LocalDateTime closeAt;

	/** 현재 공고 버전 (요건을 고치면 +1) */
	@Column(name = "current_version", nullable = false)
	private Integer currentVersion = 1;

	/** 게시 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 20)
	private PostingStatus status = PostingStatus.DRAFT;

	/** 등록·수집 일시 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;
}
