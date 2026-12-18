package com.proof.posting.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.posting.entity.Requirement;

// table: requirements
public interface RequirementRepository extends JpaRepository<Requirement, Long> {
    // 같은 공고의 이전 버전 요건이 섞이지 않도록 버전까지 함께 조회
    List<Requirement> findAllByPosting_IdAndPostingVersion(Long postingId, Integer postingVersion);

    // 공고를 지울 때 모든 버전의 요건을 지운다.
    @Modifying
    @Query(value = "DELETE FROM requirements WHERE posting_id = :postingId", nativeQuery = true)
    void deleteAllByPostingId(@Param("postingId") Long postingId);
}
