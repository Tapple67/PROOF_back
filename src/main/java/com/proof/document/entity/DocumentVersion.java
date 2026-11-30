package com.proof.document.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: document_versions
/**
 * 자료 버전 — 자료의 불변 버전 (이력서 v2 → v3, GitHub 커밋). 분석·지원은 버전 단위 (P03, P13, P14)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "document_versions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentVersion {

	/** 버전 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 원본 자료 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "document_id", nullable = false)
	private Document document;

	/** 버전 번호 (v2, v3) */
	@Column(name = "version_no", nullable = false)
	private Integer versionNo;

	/** 업로드 파일명 (출처 '파일명') */
	@Column(name = "file_name", length = 255)
	private String fileName;

	/** 파일 저장 경로 */
	@Column(name = "s3_key", length = 500)
	private String s3Key;

	/** GitHub 저장소 주소 */
	@Column(name = "repo_url", length = 500)
	private String repoUrl;

	/** GitHub 커밋 (P14 'q-flow@a1b2c3d') */
	@Column(name = "commit_sha", length = 40)
	private String commitSha;

	/** 페이지 수 (P03 '2페이지') */
	@Column(name = "page_count")
	private Integer pageCount;

	/** 텍스트 추출 방식 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "extract_method", length = 20)
	private ExtractMethod extractMethod;

	/** 추출 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "parse_status", nullable = false, length = 20)
	private ParseStatus parseStatus = ParseStatus.PENDING;

	/** 업로드 일시 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;
}
