package com.proof.analysis.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.analysis.entity.Evidence;

// table: evidences
public interface EvidenceRepository extends JpaRepository<Evidence, Long> {

}
