package com.proof.analysis.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.analysis.entity.Analysis;

// table: analyses
public interface AnalysisRepository extends JpaRepository<Analysis, Long> {

}
