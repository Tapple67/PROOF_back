package com.proof.application.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.application.entity.Application;

// table: applications
public interface ApplicationRepository extends JpaRepository<Application, Long> {
    // 지원자와 공고가 일치하는 분석을 제출 기록에 고정하고 지원서 ID를 반환
    @Query(value = """
            WITH inserted AS (
                INSERT INTO applications (posting_id, user_id, analysis_id)
                SELECT a.posting_id, a.user_id, a.id
                FROM analyses a
                WHERE a.id = :analysisId
                  AND a.user_id = :userId
                  AND a.posting_id = :postingId
                RETURNING id
            )
            SELECT id FROM inserted
            """, nativeQuery = true)
    Optional<Long> insertSubmission(
            @Param("postingId") Long postingId,
            @Param("userId") Long userId,
            @Param("analysisId") Long analysisId);

    // 자사 공고에 접수된 지원서 목록과 상세를 조회
    List<Application> findAllByPosting_IdAndPosting_Company_Id(Long postingId, Long companyId);

    Optional<Application> findByIdAndPosting_Company_Id(Long applicationId, Long companyId);

    // 자사 공고에 접수된 지원서의 검토 상태만 변경
    @Modifying
    @Query(value = """
            UPDATE applications AS a
            SET status = :status
            FROM postings AS p
            WHERE a.id = :applicationId
              AND p.id = a.posting_id
              AND p.company_id = :companyId
            """, nativeQuery = true)
    int updateReviewStatus(
            @Param("applicationId") Long applicationId, 
            @Param("companyId") Long companyId, 
            @Param("status") String status);
}
