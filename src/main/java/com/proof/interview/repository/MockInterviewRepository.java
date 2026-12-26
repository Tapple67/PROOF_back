package com.proof.interview.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.interview.entity.InterviewStatus;
import com.proof.interview.entity.MockInterview;

import jakarta.persistence.LockModeType;

// table: mock_interviews
public interface MockInterviewRepository extends JpaRepository<MockInterview, Long> {

    @EntityGraph(attributePaths = {"application", "application.posting"})
    Optional<MockInterview> findByIdAndApplication_User_Id(Long id, Long userId);

    @EntityGraph(attributePaths = {"application", "application.posting"})
    List<MockInterview> findAllByApplication_User_IdOrderByCreatedAtDescIdDesc(Long userId);

    Optional<MockInterview> findFirstByApplication_IdAndStatusIn(
            Long applicationId, Collection<InterviewStatus> statuses);

    // 답변 제출 · 채점 저장 · 종료가 겹치지 않게 면접 행을 잠근다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from MockInterview i where i.id = :id")
    Optional<MockInterview> findForUpdate(@Param("id") Long id);

    // 서버가 꺼져서 멈춘 작업 (질문 생성 · 채점 · 피드백)
    @Query("""
            select i.id from MockInterview i
            where i.status in (com.proof.interview.entity.InterviewStatus.PREPARING,
                               com.proof.interview.entity.InterviewStatus.FINISHING)
               or (i.status = com.proof.interview.entity.InterviewStatus.IN_PROGRESS
                   and exists (select 1 from MockInterviewTurn t where t.interview = i
                               and t.status = com.proof.interview.entity.TurnStatus.ANSWERED))
            """)
    List<Long> findUnfinishedIds();
}
