package com.proof.application.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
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

    // 로그인 회원이 제출한 지원서를 공고와 제출 당시 분석 결과까지 최근 제출 순으로 조회
    @EntityGraph(attributePaths = {"posting", "analysis"})
    List<Application> findAllByUser_IdOrderBySubmittedAtDescIdDesc(Long userId);

    // 자사 공고에 제출된 지원자 정보와 제출 당시 분석 결과를 함께 조회
    @EntityGraph(attributePaths = {"user", "analysis"})
    List<Application> findAllByPosting_IdAndPosting_Company_Id(
            Long postingId, Long companyId);

    // 자사 공고마다 전체 지원자 수와 아직 검토하지 않은 지원자 수를 한 번에 조회
    @Query("""
            SELECT a.posting.id AS postingId,
                   COUNT(a) AS total,
                   COUNT(CASE WHEN a.status = com.proof.application.entity.ApplicationStatus.SUBMITTED
                              THEN 1 END) AS unreviewed
            FROM Application a
            WHERE a.posting.company.id = :companyId
            GROUP BY a.posting.id
            """)
    List<ApplicantCount> countApplicantsByPosting(@Param("companyId") Long companyId);

    interface ApplicantCount {
        Long getPostingId();
        long getTotal();
        long getUnreviewed();
    }

    // 자사 공고에 접수된 지원서 상세 조회
    Optional<Application> findByIdAndPosting_Company_Id(
            Long applicationId, Long companyId);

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
