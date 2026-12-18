package com.proof.analysis.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.analysis.entity.Analysis;

// table: analyses
public interface AnalysisRepository extends JpaRepository<Analysis, Long> {

    // 자료의 버전 중 하나라도 사용한 분석(매칭·추천)을 찾는다.
    @Query(value = """
            SELECT a.id FROM analyses a
            WHERE EXISTS (
                SELECT 1 FROM document_versions v
                WHERE v.document_id = :documentId
                  AND a.version_ids @> jsonb_build_array(v.id)
            )
            """, nativeQuery = true)
    List<Long> findIdsByDocumentId(@Param("documentId") Long documentId);

    @Query(value = "SELECT a.id FROM analyses a WHERE a.posting_id = :postingId", nativeQuery = true)
    List<Long> findIdsByPostingId(@Param("postingId") Long postingId);

    // 지원서에 붙은 분석은 기업이 지원서를 볼 때 필요하므로 지우지 않는다.
    @Query(value = "SELECT count(*) FROM applications WHERE analysis_id IN (:analysisIds)", nativeQuery = true)
    long countApplications(@Param("analysisIds") List<Long> analysisIds);

    @Query(value = "SELECT count(*) FROM applications WHERE posting_id = :postingId", nativeQuery = true)
    long countApplicationsByPostingId(@Param("postingId") Long postingId);

    // 분석을 지우기 전에 그 분석을 참조하는 근거, 수정 제안, 요건별 결과를 먼저 지운다.
    @Modifying
    @Query(value = """
            DELETE FROM evidences
            WHERE result_id IN (SELECT id FROM requirement_results WHERE analysis_id IN (:analysisIds))
            """, nativeQuery = true)
    void deleteEvidences(@Param("analysisIds") List<Long> analysisIds);

    @Modifying
    @Query(value = "DELETE FROM revision_suggestions WHERE analysis_id IN (:analysisIds)", nativeQuery = true)
    void deleteRevisionSuggestions(@Param("analysisIds") List<Long> analysisIds);

    @Modifying
    @Query(value = "DELETE FROM requirement_results WHERE analysis_id IN (:analysisIds)", nativeQuery = true)
    void deleteRequirementResults(@Param("analysisIds") List<Long> analysisIds);

    @Modifying
    @Query(value = "DELETE FROM analyses WHERE id IN (:analysisIds)", nativeQuery = true)
    void deleteAllByIds(@Param("analysisIds") List<Long> analysisIds);
}
