package com.proof.interview.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// table: mock_interview_turns
/** 면접 문답 1개. n번째 질문의 순번은 2n-1, 그 꼬리 질문은 2n이다. */
@Entity
@Table(name = "mock_interview_turns")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MockInterviewTurn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "mock_interview_id", nullable = false)
    private MockInterview interview;

    /** 직접 만든 원본 질문 — 이 질문의 답으로 채점한다 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private InterviewQuestion question;

    /** 꼬리 질문이면 원래 문답 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_turn_id")
    private MockInterviewTurn parent;

    @Column(name = "turn_no", nullable = false)
    private Integer turnNo;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private TurnStatus status = TurnStatus.WAITING;

    /** 지원자에게 보여 준 질문 */
    @Column(name = "question_text", nullable = false, columnDefinition = "TEXT")
    private String questionText;

    /** 질문 당시의 채점 기준 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "key_points", nullable = false, columnDefinition = "jsonb")
    private List<String> keyPoints;

    @Column(name = "answer_text", columnDefinition = "TEXT")
    private String answerText;

    /** 포인트별 판정. 채점에 실패하면 NULL */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result", columnDefinition = "jsonb")
    private List<PointResult> result;

    /** 이 답변만의 점수(%) */
    @Column(name = "score", precision = 5, scale = 2)
    private BigDecimal score;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "verdict", length = 20)
    private AnswerVerdict verdict;

    @Column(name = "feedback", columnDefinition = "TEXT")
    private String feedback;

    @Column(name = "improved_answer", columnDefinition = "TEXT")
    private String improvedAnswer;

    @Column(name = "answered_at")
    private LocalDateTime answeredAt;

    public static MockInterviewTurn first(
            MockInterview interview, InterviewQuestion question, int questionNo, String questionText) {
        return create(interview, question, null, questionNo * 2 - 1, questionText, question.getKeyPoints());
    }

    public static MockInterviewTurn followUp(MockInterviewTurn parent, String questionText, List<String> keyPoints) {
        return create(parent.interview, parent.question, parent, parent.turnNo + 1, questionText, keyPoints);
    }

    private static MockInterviewTurn create(
            MockInterview interview, InterviewQuestion question, MockInterviewTurn parent,
            int turnNo, String questionText, List<String> keyPoints) {
        MockInterviewTurn turn = new MockInterviewTurn();
        turn.interview = interview;
        turn.question = question;
        turn.parent = parent;
        turn.turnNo = turnNo;
        turn.questionText = questionText;
        turn.keyPoints = List.copyOf(keyPoints);
        return turn;
    }

    public boolean isFollowUp() {
        return parent != null;
    }

    public int getQuestionNo() {
        return (turnNo + 1) / 2;
    }

    public void answer(String answerText) {
        this.answerText = answerText;
        this.answeredAt = LocalDateTime.now();
        this.status = TurnStatus.ANSWERED;
    }

    public void grade(List<PointResult> result, BigDecimal score, AnswerVerdict verdict) {
        this.result = result;
        this.score = score;
        this.verdict = verdict;
        this.status = TurnStatus.DONE;
    }

    /** 채점하지 못해도 면접은 계속한다. 끝날 때 한 번 더 채점한다. */
    public void skipGrading() {
        this.status = TurnStatus.DONE;
    }

    public void writeFeedback(String feedback, String improvedAnswer) {
        this.feedback = feedback;
        this.improvedAnswer = improvedAnswer;
    }
}
