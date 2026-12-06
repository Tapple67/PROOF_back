package com.proof.posting.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.proof.company.entity.Company;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.entity.Posting;
import com.proof.posting.entity.PostingStatus;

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

    // 게시 기업과 화면 입력값을 저장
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

    // 현재 MySQL 연결에서 방금 생성한 공고의 AUTO_INCREMENT ID를 조회
    @Query(value = "SELECT LAST_INSERT_ID()", nativeQuery = true)
    Long findLastInsertedId();

    List<Posting> findAllByStatus(PostingStatus status);
    
    Optional<Posting> findByIdAndStatus(Long id, PostingStatus status);
}
