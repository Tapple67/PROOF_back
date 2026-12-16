package com.proof.coverletter.entity;

import com.proof.coverletter.dto.FeedbackResult;
import com.proof.document.entity.DocumentVersion;
import com.proof.posting.entity.Posting;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: cover_letter_feedbacks
/**
 * 자소서 첨삭 결과 — 이력서 버전 1개 × 공고 버전 1개의 자기소개 첨삭 결과 (P11)
 * <p>resources/db/pgSchema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "cover_letter_feedbacks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CoverLetterFeedback {

    /** 첨삭 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 첨삭한 이력서 버전 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "version_id", nullable = false)
    private DocumentVersion version;

    /** 첨삭 기준 공고 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "posting_id", nullable = false)
    private Posting posting;

    /** 첨삭 당시 공고 버전 (요건이 바뀌면 새로 첨삭) */
    @Column(name = "posting_version", nullable = false)
    private Integer postingVersion;

    /** 첨삭 결과 전체 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result", nullable = false, columnDefinition = "jsonb")
    private FeedbackResult result;

    /** 첨삭 일시 (다시 첨삭하면 갱신) */
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public static CoverLetterFeedback create(DocumentVersion version, Posting posting, int postingVersion) {
        CoverLetterFeedback feedback = new CoverLetterFeedback();
        feedback.version = version;
        feedback.posting = posting;
        feedback.postingVersion = postingVersion;
        return feedback;
    }

    public void update(FeedbackResult result) {
        this.result = result;
        this.createdAt = LocalDateTime.now();
    }
}
