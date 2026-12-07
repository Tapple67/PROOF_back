package com.proof.coverletter.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class CoverLetterDto {

    private CoverLetterDto() {
    }

    // 자소서 문항 한 개의 질문, 답변, 글자 수 제한
    public record AnswerInput(
            @NotNull @Positive Integer questionNo,
            @NotBlank @Size(max = 300) String question,
            @NotNull @Size(max = 10000) String answer,
            @Positive Integer charLimit) {
    }

    public record CreateRequest(
            @NotNull @Positive Long postingId,
            @NotBlank @Size(max = 200) String title,
            @NotNull @Size(min = 1, max = 30) List<@NotNull @Valid AnswerInput> answers) {
    }

    // 복사할 때는 대상 공고 ID와 새 자소서 제목을 받는다.
    public record CopyRequest(
            @NotNull @Positive Long postingId,
            @NotBlank @Size(max = 200) String title) {
    }

    public record RevisionRequest(
            @NotNull @Size(min = 1, max = 30) List<@NotNull @Valid AnswerInput> answers) {
    }

    public record Summary(
            Long documentId,
            Long postingId,
            String postingTitle,
            String title) {
    }

    public record Version(Long versionId, int versionNo) {
    }

    public record Detail(
            Summary document,
            List<Version> versions,
            Version selectedVersion,
            List<AnswerInput> answers) {
    }
}