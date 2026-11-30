package com.proof.analysis.entity;

import com.proof.document.entity.Chunk;
import com.proof.experience.entity.ExperienceSpace;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: evidences
/**
 * 근거 — 요건 결과의 근거. 자료 문단 또는 경험 공간 노드를 가리킴 (P12, C05)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "evidences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Evidence {

	/** 근거 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 요건 결과 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "result_id", nullable = false)
	private RequirementResult result;

	/** 근거 출처 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "source_type", nullable = false, length = 20)
	private EvidenceSource sourceType;

	/** 근거 문단 (source_type = CHUNK) */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "chunk_id")
	private Chunk chunk;

	/** 근거 경험 공간 (source_type = SPACE, 예: GitHub › q-flow › 문제 해결) */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "space_id")
	private ExperienceSpace space;

	/** 근거 역할 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "evidence_role", nullable = false, length = 20)
	private EvidenceRole evidenceRole = EvidenceRole.SUPPORT;

	/** 화면에 보여줄 관련 문장 */
	@Column(name = "quote", nullable = false, columnDefinition = "TEXT")
	private String quote;

	/** 표시 순서 */
	@Column(name = "rank_no", nullable = false)
	private Integer rankNo;
}
