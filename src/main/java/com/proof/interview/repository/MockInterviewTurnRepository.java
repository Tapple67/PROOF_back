package com.proof.interview.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.interview.entity.MockInterviewTurn;

// table: mock_interview_turns
public interface MockInterviewTurnRepository extends JpaRepository<MockInterviewTurn, Long> {

    @EntityGraph(attributePaths = "question")
    List<MockInterviewTurn> findAllByInterview_IdOrderByTurnNo(Long interviewId);
}
