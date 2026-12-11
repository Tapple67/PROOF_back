package com.proof.analysis.dto;

import com.proof.posting.entity.RequirementKind;
import java.util.List;

// 비교한 공고 버전, 선택한 자료 버전, 요건별 검색 결과를 반환한다.
public record AnalysisDetailResponse(
        Long postingId,
        Integer postingVersion,
        List<SelectedVersion> selectedVersions,
        List<RequirementComparison> results
) {

    // 화면에서 근거가 어느 자료의 몇 번째 버전인지 표시할 때 사용한다.
    public record SelectedVersion(
            Long versionId,
            String title,
            Integer versionNo,
            String fileName
    ) {}

    // 공고 요건 한 건에 연결된 후보 문단을 담는다.
    public record RequirementComparison(
            Long requirementId,
            RequirementKind kind,
            String content,
            List<Candidate> candidates
    ) {}

    // Python 검색 결과의 문서 버전 ID, 청크 번호, 원문, 유사도를 담는다.
    public record Candidate(
            Long versionId,
            Integer chunkIndex,
            String content,
            Double similarity
    ) {}
}