package com.proof.posting.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: requirements
/**
 * 공고 요건 — 필수·우대·담당 업무·인재상. 공고 버전별로 고정 (C03, P10)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "requirements")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Requirement {

	/** 요건 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 소속 공고 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "posting_id", nullable = false)
	private Posting posting;

	/** 공고 버전. 지원 당시 요건이 그대로 남도록 버전별로 행을 둠 */
	@Column(name = "posting_version", nullable = false)
	private Integer postingVersion;

	/** 요건 종류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "kind", nullable = false, length = 20)
	private RequirementKind kind;

	/** 요건 문장 (예: 운영 중 발생한 문제를 해결한 경험) */
	@Column(name = "content", nullable = false, columnDefinition = "TEXT")
	private String content;

	/** 정규화 키워드 (예: 테스트 코드) */
	@Column(name = "keyword", length = 100)
	private String keyword;

	/** 요건이 나온 공고 본문 문장 (P10 본문 강조) */
	@Column(name = "source_text", columnDefinition = "TEXT")
	private String sourceText;
}
