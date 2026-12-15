package com.proof.analysis.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.analysis.entity.RequirementResult;

// table: requirement_results
public interface RequirementResultRepository extends JpaRepository<RequirementResult, Long> {
    // 제출한 분석의 요건별 판정과 근거를 표시 순서대로 조회
    @Query(value = """
            SELECT rr.id         AS "resultId",
                   r.id          AS "requirementId",
                   r.content     AS "requirementContent",
                   rr.verdict    AS "verdict",
                   e.id          AS "evidenceId",
                   e.source_type AS "sourceType",
                   e.quote       AS "evidenceQuote"
            FROM requirement_results rr
            JOIN requirements r ON r.id = rr.requirement_id
            LEFT JOIN evidences e ON e.result_id = rr.id
            WHERE rr.analysis_id = :analysisId
            ORDER BY rr.id, e.rank_no, e.id
            """, nativeQuery = true)
    List<ReviewRow> findReviewRowsByAnalysisId(@Param("analysisId") Long analysisId);

    interface ReviewRow {
        Long getResultId();
        Long getRequirementId();
        String getRequirementContent();
        String getVerdict();
        Long getEvidenceId();
        String getSourceType();
        String getEvidenceQuote();
    }

    // 지원자들이 제출한 분석의 누락 요건을 함께 조회
    @Query(value = """
            SELECT rr.analysis_id AS "analysisId",
                   r.content AS "content"
            FROM requirement_results rr
            JOIN requirements r ON r.id = rr.requirement_id
            WHERE rr.analysis_id IN (:analysisIds)
              AND rr.verdict = 'NOT_FOUND'
            ORDER BY rr.analysis_id, rr.id
            """, nativeQuery = true)
    List<MissingRequirementRow> findMissingRequirements(
            @Param("analysisIds") List<Long> analysisIds);

    interface MissingRequirementRow {
        Long getAnalysisId();
        String getContent();
    }
}
