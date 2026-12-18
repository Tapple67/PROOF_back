package com.proof.analysis.service;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.proof.analysis.repository.AnalysisRepository;

import lombok.RequiredArgsConstructor;

// 자료나 공고를 지울 때 그것으로 만든 분석(매칭·추천 결과)을 함께 지운다.
@Component
@RequiredArgsConstructor
public class AnalysisCleanup {

    private final AnalysisRepository analyses;

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> findIdsByDocumentId(Long documentId) {
        return analyses.findIdsByDocumentId(documentId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Long> findIdsByPostingId(Long postingId) {
        return analyses.findIdsByPostingId(postingId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hasApplicants(Long postingId) {
        return analyses.countApplicationsByPostingId(postingId) > 0;
    }

    // 지원서에 쓰인 분석이 하나라도 있으면 true다.
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean usedByApplication(List<Long> analysisIds) {
        return !analysisIds.isEmpty() && analyses.countApplications(analysisIds) > 0;
    }

    // DB가 참조 순서를 지키도록 근거 → 수정 제안 → 요건별 결과 → 분석 순서로 지운다.
    @Transactional(propagation = Propagation.MANDATORY)
    public void deleteAll(List<Long> analysisIds) {
        if (analysisIds.isEmpty()) {
            return;
        }
        analyses.deleteEvidences(analysisIds);
        analyses.deleteRevisionSuggestions(analysisIds);
        analyses.deleteRequirementResults(analysisIds);
        analyses.deleteAllByIds(analysisIds);
    }
}
