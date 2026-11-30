package com.proof.experience.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.experience.entity.ExperienceSpace;

// table: experience_spaces
public interface ExperienceSpaceRepository extends JpaRepository<ExperienceSpace, Long> {

}
