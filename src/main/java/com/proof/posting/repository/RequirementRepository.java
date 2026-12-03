package com.proof.posting.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.posting.entity.Requirement;

// table: requirements
public interface RequirementRepository extends JpaRepository<Requirement, Long> {

}
