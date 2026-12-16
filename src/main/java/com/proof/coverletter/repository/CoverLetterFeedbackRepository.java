package com.proof.coverletter.repository;

import com.proof.coverletter.entity.CoverLetterFeedback;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

// table: cover_letter_feedbacks
public interface CoverLetterFeedbackRepository extends JpaRepository<CoverLetterFeedback, Long> {

    // 같은 이력서 버전과 같은 공고 버전의 첨삭 결과는 하나만 있다.
    Optional<CoverLetterFeedback> findByVersion_IdAndPosting_IdAndPostingVersion(
            Long versionId, Long postingId, Integer postingVersion);
}
