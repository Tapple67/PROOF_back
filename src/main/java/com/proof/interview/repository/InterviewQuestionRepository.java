package com.proof.interview.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.interview.entity.InterviewQuestion;

// table: interview_questions
public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {
}
