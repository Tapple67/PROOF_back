package com.proof.posting.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.proof.company.entity.Company;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.dto.PostingUpdateRequest;
import com.proof.posting.entity.CollectSource;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingAnalysisStatus;
import com.proof.posting.entity.PostingStatus;

import jakarta.persistence.LockModeType;

public interface PostingRepository extends JpaRepository<Posting, Long> {

    // 기존 텍스트 공고 등록에서도 같은 INSERT를 사용한다.
    @Transactional
    default Long insertManual(Company company, PostingCreateRequest request) {
        return insertManual(company, request, null, null, null);
    }

    // 서비스가 저장한 파일의 경로와 메타데이터를 공고에 기록한다.
    @Transactional
    default Long insertManual(
            Company company,
            PostingCreateRequest request,
            String fileKey,
            String fileName,
            String fileContentType) {
        return insertPosting(
                company.getId(),
                company.getName(),
                request,
                request.getStatus().name(),
                fileKey,
                fileName,
                fileContentType);
    }

    // 등록 경로, 공고 버전, 생성 시각은 DB 기본값을 사용한다.
    @Query(value = """
            WITH inserted AS (
                INSERT INTO postings (
                    company_id, org_name, title, job_category, career_level,
                    employment_type, location, source_url,
                    close_at, keywords, description, status,
                    original_file_key, original_file_name, original_file_content_type
                ) VALUES (
                    :companyId, :orgName, :#{#request.title},
                    :#{#request.jobCategory}, :#{#request.careerLevel},
                    :#{#request.employmentType}, :#{#request.location}, :#{#request.sourceUrl},
                    :#{#request.closeAt}, :#{#request.keywords},
                    :#{#request.description}, :status,
                    :fileKey, :fileName, :fileContentType
                )
                RETURNING id
            )
            SELECT id FROM inserted
            """, nativeQuery = true)
    Long insertPosting(
            @Param("companyId") Long companyId,
            @Param("orgName") String orgName,
            @Param("request") PostingCreateRequest request,
            @Param("status") String status,
            @Param("fileKey") String fileKey,
            @Param("fileName") String fileName,
            @Param("fileContentType") String fileContentType);

    // 게시 중이면서 마감되지 않은 공고를 검색하고 조건으로 거른다. 빈 글자인 조건은 쓰지 않는다.
    // 경력은 '신입'을 고르면 '신입·경력'도, 어느 쪽을 골라도 '무관'이 함께 나오게 한다.
    @Query("""
            SELECT p
            FROM Posting p
            WHERE p.status = :status
              AND (p.closeAt IS NULL OR p.closeAt > :now)
              AND (:jobCategory = '' OR p.jobCategory = :jobCategory)
              AND (:employmentType = '' OR p.employmentType = :employmentType)
              AND (
                    :careerLevel = ''
                    OR p.careerLevel = '무관'
                    OR LOCATE(:careerLevel, p.careerLevel) > 0
              )
              AND (
                    :keyword = ''
                    OR LOCATE(LOWER(:keyword), LOWER(p.title)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.orgName)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.jobCategory)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.location)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.keywords)) > 0
              )
            """)
    Page<Posting> findOpenPostings(
            @Param("status") PostingStatus status,
            @Param("now") LocalDateTime now,
            @Param("keyword") String keyword,
            @Param("jobCategory") String jobCategory,
            @Param("careerLevel") String careerLevel,
            @Param("employmentType") String employmentType,
            Pageable pageable);

    // 마감되지 않은 자사 공고를 통합 검색하고 게시 상태로 필터링한다.
    // 검색어가 없으면 빈 글자를 받는다. null은 글자 타입으로 인식되지 않아 LOWER에서 오류가 난다.
    @Query("""
            SELECT p
            FROM Posting p
            WHERE p.company.id = :companyId
              AND (p.closeAt IS NULL OR p.closeAt > :now)
              AND (:status IS NULL OR p.status = :status)
              AND (
                    :keyword = ''
                    OR LOCATE(LOWER(:keyword), LOWER(p.title)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.jobCategory)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.careerLevel)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.employmentType)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.location)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.keywords)) > 0
                    OR LOCATE(LOWER(:keyword), LOWER(p.description)) > 0
              )
            """)
    Page<Posting> findCompanyPostings(
            @Param("companyId") Long companyId,
            @Param("now") LocalDateTime now,
            @Param("keyword") String keyword,
            @Param("status") PostingStatus status,
            Pageable pageable);

    // 게시 상태를 기준으로 공고 상세를 조회한다.
    Optional<Posting> findByIdAndStatus(Long id, PostingStatus status);

    // 소속 기업의 공고를 상태에 관계없이 최신 등록순으로 조회한다.
    List<Posting> findAllByCompany_IdOrderByIdDesc(Long companyId);

    // 구직자에게 보여 줄 공고별 지원자 수
    interface ApplicantTotal {
        Long getPostingId();
        Long getApplicantCount();
    }

    // 한 페이지에 나오는 공고들의 지원자 수를 한 번에 집계한다. 지원자가 없는 공고는 결과에 없다.
    @Query("""
            SELECT a.posting.id AS postingId, COUNT(a) AS applicantCount
            FROM Application a
            WHERE a.posting.id IN :postingIds
            GROUP BY a.posting.id
            """)
    List<ApplicantTotal> countApplicants(@Param("postingIds") List<Long> postingIds);

    // 공고별 전체 지원자 수와 신규 지원자 수
    interface PostingApplicantCount {
        Long getPostingId();
        Long getApplicantCount();
        Long getNewApplicantCount();
    }

    // 자사 공고별 전체 지원자 수와 신규 지원자 수를 한 번에 집계한다.
    @Query(value = """
            SELECT p.id AS "postingId",
                   COUNT(a.id) AS "applicantCount",
                   COUNT(a.id) FILTER (
                       WHERE a.status = 'SUBMITTED'
                   ) AS "newApplicantCount"
            FROM postings p
            LEFT JOIN applications a ON a.posting_id = p.id
            WHERE p.company_id = :companyId
            GROUP BY p.id
            """, nativeQuery = true)
    List<PostingApplicantCount> findApplicantCountsByCompanyId(
            @Param("companyId") Long companyId);

    // 임시 저장 공고도 해당 기업 소유일 때만 조회한다.
    Optional<Posting> findByIdAndCompany_Id(Long id, Long companyId);

    // 수정·삭제할 공고의 행을 트랜잭션이 끝날 때까지 잠근다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Posting p where p.id = :postingId")
    Optional<Posting> findForUpdate(@Param("postingId") Long postingId);

    // 기존 수정 경로에서는 첨부를 그대로 유지한다.
    default void updateOwnedPosting(
            Long postingId,
            Long companyId,
            PostingUpdateRequest request,
            String status) {
        updateOwnedPostingWithOriginal(postingId, companyId, request, status, null, null, null);
    }

    // 본문이나 원본 파일이 달라질 때 공고 버전을 올린다.
    @Modifying
    @Query(value = """
            UPDATE postings
            SET current_version = CASE
                    WHEN description IS DISTINCT FROM :#{#request.description}
                      OR original_file_key IS DISTINCT FROM COALESCE(:fileKey, original_file_key)
                    THEN current_version + 1
                    ELSE current_version
                END,
                title = :#{#request.title},
                job_category = :#{#request.jobCategory},
                career_level = :#{#request.careerLevel},
                employment_type = :#{#request.employmentType},
                location = :#{#request.location},
                source_url = :#{#request.sourceUrl},
                close_at = :#{#request.closeAt},
                keywords = :#{#request.keywords},
                description = :#{#request.description},
                status = :status,
                original_file_key = COALESCE(:fileKey, original_file_key),
                original_file_name = COALESCE(:fileName, original_file_name),
                original_file_content_type = COALESCE(:fileContentType, original_file_content_type)
            WHERE id = :postingId
              AND company_id = :companyId
            """, nativeQuery = true)
    void updateOwnedPostingWithOriginal(
            @Param("postingId") Long postingId,
            @Param("companyId") Long companyId,
            @Param("request") PostingUpdateRequest request,
            @Param("status") String status,
            @Param("fileKey") String fileKey,
            @Param("fileName") String fileName,
            @Param("fileContentType") String fileContentType);

    // 게시와 같은 트랜잭션에서 분석 중으로 표시한다.
    // 바꾼 뒤 같은 트랜잭션에서 공고를 다시 읽어도 예전 상태가 남지 않게 한다.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Posting p SET p.status = :status WHERE p.id = :postingId")
    void updateStatus(@Param("postingId") Long postingId, @Param("status") PostingStatus status);

    @Modifying
    @Query("UPDATE Posting p SET p.analysisStatus = :status WHERE p.id = :postingId")
    void updateAnalysisStatus(
            @Param("postingId") Long postingId,
            @Param("status") PostingAnalysisStatus status);

    // 분석하는 동안 공고가 수정됐으면 이전 버전의 결과로 덮어쓰지 않는다.
    @Modifying
    @Query("""
            UPDATE Posting p
            SET p.analysisStatus = :status
            WHERE p.id = :postingId
              AND p.currentVersion = :version
            """)
    void finishAnalysis(
            @Param("postingId") Long postingId,
            @Param("version") int version,
            @Param("status") PostingAnalysisStatus status);

    // 수집처와 외부 공고 ID로 이미 수집된 공고를 찾는다.
    Optional<Posting> findByCollectSourceAndExternalId(CollectSource collectSource, String externalId);
}