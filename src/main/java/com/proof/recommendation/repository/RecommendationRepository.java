package com.proof.recommendation.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.recommendation.entity.Recommendation;

// table: recommendations
public interface RecommendationRepository extends JpaRepository<Recommendation, Long> {

}
