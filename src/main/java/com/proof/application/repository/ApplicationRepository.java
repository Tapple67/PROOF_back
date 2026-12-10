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
    // 지원자와 대상 공고가 일치하는 분석 ID를 제출 기록에 고정
    @Modifying
    @Query(value = """
            INSERT INTO applications (posting_id, user_id, analysis_id)
            SELECT a.posting_id, a.user_id, a.id
            FROM analyses a
            WHERE a.id = :analysisId
              AND a.user_id = :userId
              AND a.posting_id = :postingId
            """, nativeQuery = true)
    int insertSubmission(
            @Param("postingId") Long postingId,
            @Param("userId") Long userId,
            @Param("analysisId") Long analysisId);

    // 같은 연결에서 방금 INSERT로 만든 ID (PostgreSQL lastval — MySQL LAST_INSERT_ID와 같은 역할)
    @Query(value = "SELECT lastval()", nativeQuery = true)
    Long findLastInsertedId();

    // 해당 기업이 게시한 공고의 지원서 목록을 조회
    List<Application> findAllByPosting_IdAndPosting_Company_Id(Long postingId, Long companyId);
    // 기업의 공고에 제출된 지원서만 상세 조회
    Optional<Application> findByIdAndPosting_Company_Id(Long applicationId, Long companyId);

    // 지원서가 담당자의 소속 기업 공고에 접수된 경우에만 상태를 변경
    @Modifying
    @Query(value = """
        UPDATE applications a
        SET status = :status
        FROM postings p
        WHERE p.id = a.posting_id
        AND a.id = :applicationId
        AND p.company_id = :companyId
        """, nativeQuery = true)

    int updateReviewStatus(
        @Param("applicationId") Long applicationId,
        @Param("companyId") Long companyId,
        @Param("status") String status);
}
