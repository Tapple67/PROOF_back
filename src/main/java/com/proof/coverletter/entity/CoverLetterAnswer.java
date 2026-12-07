package com.proof.coverletter.entity;

import com.proof.document.entity.DocumentVersion;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// table: cover_letter_answers
/**
 * 자소서 문항 — 자기소개서 버전의 문항별 질문과 답변·글자 수 제한 (P11)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "cover_letter_answers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CoverLetterAnswer {

	/** 문항 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 자기소개서 버전 (첨삭을 반영하면 새 버전) */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "version_id", nullable = false)
	private DocumentVersion version;

	/** 문항 번호 */
	@Column(name = "question_no", nullable = false)
	private Integer questionNo;

	/** 문항 질문 (예: 지원 동기와 문제 해결 경험) */
	@Column(name = "question", nullable = false, length = 300)
	private String question;

	/** 답변 내용 */
	@Column(name = "answer", nullable = false, columnDefinition = "TEXT")
	private String answer;

	/** 글자 수 제한 (예: 1,000자) */
	@Column(name = "char_limit")
	private Integer charLimit;

	// 문항과 답변이 속한 자기소개서 버전
	public static CoverLetterAnswer create(
            DocumentVersion version,
            int questionNo,
            String question,
            String answer,
            Integer charLimit) {

        CoverLetterAnswer item = new CoverLetterAnswer();
        item.version = version;
        item.questionNo = questionNo;
        item.question = question;
        item.answer = answer;
        item.charLimit = charLimit;
        return item;
    }
}
