package com.proof.coverletter.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.coverletter.entity.CoverLetterAnswer;

// table: cover_letter_answers
public interface CoverLetterAnswerRepository extends JpaRepository<CoverLetterAnswer, Long> {

}
