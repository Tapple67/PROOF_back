package com.proof.document.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// table: chunks
/**
 * 문단 — 버전을 나눈 검색 단위. 원문과 출처(페이지·GitHub 경로·자소서 문항) 보유 (P12)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "chunks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Chunk {

	/** 문단 ID (벡터 DB point id와 같음) */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 소속 버전 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "version_id", nullable = false)
	private DocumentVersion version;

	/** 버전 안 순번 */
	@Column(name = "chunk_index", nullable = false)
	private Integer chunkIndex;

	/** 문단 원문 (OCR 결과는 사용자가 고칠 수 있음, P03) */
	@Column(name = "content", nullable = false, columnDefinition = "TEXT")
	private String content;

	/** PDF 페이지 (출처 'p.4') */
	@Column(name = "page_no")
	private Integer pageNo;

	/** GitHub 경로·PR (예: q-flow/README.md, PR #41) 또는 자소서 문항 */
	@Column(name = "source_path", length = 500)
	private String sourcePath;
}
