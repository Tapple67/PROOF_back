package com.proof.analysis.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.analysis.entity.RequirementResult;

// table: requirement_results
public interface RequirementResultRepository extends JpaRepository<RequirementResult, Long> {

}
