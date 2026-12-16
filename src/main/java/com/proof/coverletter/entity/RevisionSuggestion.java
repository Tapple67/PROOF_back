package com.proof.coverletter.entity;

import com.proof.analysis.entity.Analysis;
import com.proof.experience.entity.ExperienceSpace;
import com.proof.posting.entity.Requirement;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: revision_suggestions
/**
 * 첨삭 제안 — 문항 답변의 삭제·추가 제안과 이유(보완·인재상·누락), 근거 경험 공간, 반영 여부 (P11)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "revision_suggestions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RevisionSuggestion {

	/** 첨삭 제안 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 대상 첨삭 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "answer_id", nullable = false)
	private CoverLetterFeedback feedback;

	/** 첨삭 기준이 된 분석 (공고 요건·근거) */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "analysis_id", nullable = false)
	private Analysis analysis;

	/** 변경 종류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "change_type", nullable = false, length = 20)
	private ChangeType changeType;

	/** 지울 원래 문장 (빨간 글자) */
	@Column(name = "before_text", columnDefinition = "TEXT")
	private String beforeText;

	/** 넣을 문장 (초록 글자) */
	@Column(name = "after_text", columnDefinition = "TEXT")
	private String afterText;

	/** 고친 이유 종류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "reason_type", nullable = false, length = 20)
	private ReasonType reasonType;

	/** 고친 이유 (예: 필수 요건 '운영 중 문제 해결' 설명이 부족했어요) */
	@Column(name = "reason", nullable = false, length = 500)
	private String reason;

	/** 관련 요건 */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "requirement_id")
	private Requirement requirement;

	/** 근거 경험 공간 (경험 공간에 있는 기록만 근거로 씀) */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "space_id")
	private ExperienceSpace space;

	/** 반영 상태 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "status", nullable = false, length = 20)
	private SuggestionStatus status = SuggestionStatus.PENDING;

	/** 답변 안 표시 순서 */
	@Column(name = "sort_order", nullable = false)
	private Integer sortOrder = 0;
}
