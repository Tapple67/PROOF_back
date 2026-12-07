package com.proof.posting.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.posting.entity.Requirement;

// table: requirements
public interface RequirementRepository extends JpaRepository<Requirement, Long> {
    // 같은 공고의 이전 버전 요건이 섞이지 않도록 버전까지 함께 조회
    List<Requirement> findAllByPosting_IdAndPostingVersion(Long postingId, Integer postingVersion);
}
