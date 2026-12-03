package com.proof.coverletter.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.coverletter.entity.RevisionSuggestion;

// table: revision_suggestions
public interface RevisionSuggestionRepository extends JpaRepository<RevisionSuggestion, Long> {

}
