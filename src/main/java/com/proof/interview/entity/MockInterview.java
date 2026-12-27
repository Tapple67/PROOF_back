package com.proof.interview.entity;

import java.time.LocalDateTime;
import java.util.List;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.proof.application.entity.Application;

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

// table: mock_interviews
/** 모의 면접 1회 — 지원서에 고정된 자료·공고 버전으로 진행한다. */
@Entity
@Table(name = "mock_interviews")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MockInterview {

    private static final int NOTICE_MAX = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    /** 요청한 질문 수 (꼬리 질문 제외) */
    @Column(name = "question_count", nullable = false)
    private Integer questionCount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private InterviewStatus status = InterviewStatus.PREPARING;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "keywords", columnDefinition = "jsonb")
    private List<InterviewKeyword> keywords;

    /** 자료 안내 또는 실패 사유 */
    @Column(name = "notice", length = NOTICE_MAX)
    private String notice;

    @Column(name = "overall_feedback", columnDefinition = "TEXT")
    private String overallFeedback;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "finished_at")
    private LocalDateTime finishedAt;

    public static MockInterview create(Application application, int questionCount) {
        MockInterview interview = new MockInterview();
        interview.application = application;
        interview.questionCount = questionCount;
        return interview;
    }

    public void start(List<InterviewKeyword> keywords, String notice) {
        this.keywords = keywords;
        this.notice = clip(notice);
        this.status = InterviewStatus.IN_PROGRESS;
    }

    public void beginFinishing() {
        this.status = InterviewStatus.FINISHING;
    }

    public void complete(String overallFeedback) {
        this.overallFeedback = overallFeedback;
        end(InterviewStatus.COMPLETED);
    }

    public void cancel() {
        end(InterviewStatus.CANCELED);
    }

    public void fail(String reason) {
        this.notice = clip(reason);
        end(InterviewStatus.FAILED);
    }

    private void end(InterviewStatus status) {
        this.status = status;
        this.finishedAt = LocalDateTime.now();
    }

    private static String clip(String text) {
        return text == null || text.length() <= NOTICE_MAX ? text : text.substring(0, NOTICE_MAX);
    }
}
