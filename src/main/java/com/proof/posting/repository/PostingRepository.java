package com.proof.posting.repository;

import java.util.List;
import java.util.Optional;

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
import com.proof.posting.entity.PostingStatus;

import jakarta.persistence.LockModeType;

// table: postings
public interface PostingRepository extends JpaRepository<Posting, Long> {
    // 공고 저장과 생성된 ID 조회를 같은 트랜잭션에서 처리
    @Transactional
    default Long insertManual(Company company, PostingCreateRequest request) {
        insertPosting(
                company.getId(),
                company.getName(),
                request,
                request.getStatus().name());

        return findLastInsertedId();
    }

    // 등록 경로, 공고 버전, 생성 시각은 DB 기본값을 사용
    @Modifying
    @Query(value = """
            INSERT INTO postings (
                company_id, org_name, title, job_category, career_level,
                close_at, keywords, description, status
            ) VALUES (
                :companyId, :orgName, :#{#request.title},
                :#{#request.jobCategory}, :#{#request.careerLevel},
                :#{#request.closeAt}, :#{#request.keywords},
                :#{#request.description}, :status
            )
            """, nativeQuery = true)
    void insertPosting(
            @Param("companyId") Long companyId,
            @Param("orgName") String orgName,
            @Param("request") PostingCreateRequest request,
            @Param("status") String status);

    // 같은 연결에서 방금 생성한 공고 ID를 조회 (PostgreSQL lastval — MySQL LAST_INSERT_ID와 같은 역할)
    @Query(value = "SELECT lastval()", nativeQuery = true)
    Long findLastInsertedId();

    // 공개 목록 및 상세 조회에 사용한다.
    List<Posting> findAllByStatus(PostingStatus status);

    Optional<Posting> findByIdAndStatus(Long id, PostingStatus status);

    // 수정 대상 공고를 조회하고 트랜잭션이 끝날 때까지 해당 행을 잠금
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Posting p where p.id = :postingId")
    Optional<Posting> findForUpdate(@Param("postingId") Long postingId);

    // 자사 공고의 화면 입력값을 수정
    // 본문을 덮어쓰기 전에 기존 본문과 비교하여 변경된 경우에만 버전을 올림
    @Modifying
    @Query(value = """
            UPDATE postings
            SET current_version = CASE
                    WHEN description <> :#{#request.description}
                    THEN current_version + 1
                    ELSE current_version
                END,
                title = :#{#request.title},
                job_category = :#{#request.jobCategory},
                career_level = :#{#request.careerLevel},
                close_at = :#{#request.closeAt},
                keywords = :#{#request.keywords},
                description = :#{#request.description},
                status = :status
            WHERE id = :postingId
              AND company_id = :companyId
            """, nativeQuery = true)
    void updateOwnedPosting(
            @Param("postingId") Long postingId,
            @Param("companyId") Long companyId,
            @Param("request") PostingUpdateRequest request,
            @Param("status") String status);

    // 수집처와 외부 공고 ID가 같은 기존 공고를 확인
    Optional<Posting> findByCollectSourceAndExternalId(CollectSource collectSource, String externalId);
}
