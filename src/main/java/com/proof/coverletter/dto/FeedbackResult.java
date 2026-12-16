package com.proof.coverletter.dto;

import java.util.List;

/**
 * 첨삭 결과 — 화면에 보내고 cover_letter_feedbacks.result에 그대로 저장한다.
 *
 * @param edits   고치면 좋은 문장
 * @param guides  설명이 부족한 요건과 수정 방향
 * @param missing 자기소개에서 찾지 못한 필수 요건
 */
public record FeedbackResult(List<Edit> edits, List<Guide> guides, List<String> missing) {

    // 추가할 문장은 beforeText가, 삭제할 문장은 afterText가 없다.
    public record Edit(String type, String title, String description, String beforeText, String afterText) {}

    public record Guide(String kind, String keyword, String feedback) {}

    public FeedbackResult withEdits(List<Edit> edits) {
        return new FeedbackResult(edits, guides, missing);
    }
}
