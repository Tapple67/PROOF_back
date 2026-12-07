package com.proof.coverletter.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.coverletter.entity.CoverLetterAnswer;

public interface CoverLetterAnswerRepository extends JpaRepository<CoverLetterAnswer, Long> {

    // 선택한 자소서 버전의 문항과 답변을 문항 번호순으로 조회한다.
    List<CoverLetterAnswer> findAllByVersion_IdOrderByQuestionNoAsc(Long versionId);
}
