package com.proof.analysis.entity;

import com.proof.posting.entity.Requirement;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: requirement_results
/**
 * 요건별 결과 — 요건 하나의 판정(충족·보완 필요·누락)과 수정 방향 (P10, P12)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "requirement_results")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequirementResult {

	/** 결과 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 소속 분석 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "analysis_id", nullable = false)
	private Analysis analysis;

	/** 대상 요건 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "requirement_id", nullable = false)
	private Requirement requirement;

	/** 판정 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "verdict", nullable = false, length = 20)
	private Verdict verdict;

	/** 수정 방향 (예: 어떤 문제에서 본인이 어떤 조치를 했는지 추가) */
	@Column(name = "feedback", columnDefinition = "TEXT")
	private String feedback;

	/** 수정 예시 문장 (P11 '예: ...') */
	@Column(name = "feedback_example", columnDefinition = "TEXT")
	private String feedbackExample;

	/** 근거가 부족한 요건의 면접 질문 (C05 '면접 질문 준비') */
	@Column(name = "interview_question", length = 300)
	private String interviewQuestion;
}
