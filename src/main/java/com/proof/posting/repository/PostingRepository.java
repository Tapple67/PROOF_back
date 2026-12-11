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

public interface PostingRepository extends JpaRepository<Posting, Long> {

    // 로그인한 담당자의 소속 기업으로 공고를 등록하고 생성된 ID를 반환한다.
    @Transactional
    default Long insertManual(Company company, PostingCreateRequest request) {
        return insertPosting(
                company.getId(),
                company.getName(),
                request,
                request.getStatus().name());
    }

    // 등록 경로, 공고 버전, 생성 시각은 DB 기본값을 사용한다.
    @Query(value = """
            WITH inserted AS (
                INSERT INTO postings (
                    company_id, org_name, title, job_category, career_level,
                    close_at, keywords, description, status
                ) VALUES (
                    :companyId, :orgName, :#{#request.title},
                    :#{#request.jobCategory}, :#{#request.careerLevel},
                    :#{#request.closeAt}, :#{#request.keywords},
                    :#{#request.description}, :status
                )
                RETURNING id
            )
            SELECT id FROM inserted
            """, nativeQuery = true)
    Long insertPosting(
            @Param("companyId") Long companyId,
            @Param("orgName") String orgName,
            @Param("request") PostingCreateRequest request,
            @Param("status") String status);

    // 공개 공고 목록과 상세를 조회할 때 게시 상태를 확인한다.
    List<Posting> findAllByStatus(PostingStatus status);

    Optional<Posting> findByIdAndStatus(Long id, PostingStatus status);

    // 소속 기업의 공고를 상태에 관계없이 최신 등록순으로 조회한다.
    List<Posting> findAllByCompany_IdOrderByIdDesc(Long companyId);

    // 임시 저장 공고도 해당 기업 소유일 때만 조회한다.
    Optional<Posting> findByIdAndCompany_Id(Long id, Long companyId);

    // 수정·삭제할 공고의 행을 트랜잭션이 끝날 때까지 잠근다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Posting p where p.id = :postingId")
    Optional<Posting> findForUpdate(@Param("postingId") Long postingId);

    // 자사 공고를 수정하고, 본문이 바뀐 경우에만 버전을 올린다.
    @Modifying
    @Query(value = """
            UPDATE postings
            SET current_version = CASE
                    WHEN description IS DISTINCT FROM :#{#request.description}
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

    // 수집처와 외부 공고 ID로 이미 수집된 공고를 찾는다.
    Optional<Posting> findByCollectSourceAndExternalId(CollectSource collectSource, String externalId);
}