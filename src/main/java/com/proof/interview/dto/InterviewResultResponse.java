package com.proof.interview.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.proof.interview.entity.AnswerVerdict;
import com.proof.interview.entity.InterviewKeyword;
import com.proof.interview.entity.MockInterview;
import com.proof.interview.entity.MockInterviewTurn;
import com.proof.interview.entity.PointResult;
import com.proof.interview.entity.TurnStatus;
import com.proof.interview.service.InterviewScoring;

/** 면접이 끝난 뒤의 결과. 답하지 않은 질문은 넣지 않는다. */
public record InterviewResultResponse(
        Long interviewId, String postingTitle, String notice, String overallFeedback, LocalDateTime finishedAt,
        List<InterviewKeyword> keywords, List<CategoryScore> categories, List<Item> items) {

    /** 기술별 평균 점수 */
    public record CategoryScore(String category, int questionCount, BigDecimal score) {
    }

    /**
     * 질문 하나의 결과. 채점하지 못했으면 점수와 판정이 null이다.
     *
     * @param firstScore 첫 답변 점수
     * @param finalScore 꼬리 질문까지 반영한 점수
     */
    public record Item(
            int questionNo, String category, String question, String answer, FollowUp followUp,
            BigDecimal firstScore, BigDecimal finalScore, AnswerVerdict verdict, List<PointResult> points,
            String feedback, String improvedAnswer) {
    }

    public record FollowUp(String question, String answer) {
    }

    public static InterviewResultResponse of(MockInterview interview, List<MockInterviewTurn> turns) {
        Map<Long, MockInterviewTurn> followUps = turns.stream()
                .filter(turn -> turn.isFollowUp() && turn.getStatus() == TurnStatus.DONE)
                .collect(Collectors.toMap(turn -> turn.getParent().getId(), Function.identity()));
        List<Item> items = turns.stream()
                .filter(turn -> !turn.isFollowUp() && turn.getStatus() == TurnStatus.DONE)
                .map(turn -> item(turn, followUps.get(turn.getId())))
                .toList();
        return new InterviewResultResponse(
                interview.getId(), interview.getApplication().getPosting().getTitle(), interview.getNotice(),
                interview.getOverallFeedback(), interview.getFinishedAt(),
                interview.getKeywords() == null ? List.of() : interview.getKeywords(), categories(items), items);
    }

    private static Item item(MockInterviewTurn turn, MockInterviewTurn followUp) {
        List<PointResult> points = turn.getResult() == null ? null
                : InterviewScoring.merge(turn.getResult(), followUp == null ? null : followUp.getResult());
        return new Item(
                turn.getQuestionNo(), turn.getQuestion().getCategory(), turn.getQuestionText(), turn.getAnswerText(),
                followUp == null ? null : new FollowUp(followUp.getQuestionText(), followUp.getAnswerText()),
                turn.getScore(),
                points == null ? null : InterviewScoring.score(points),
                points == null ? null : InterviewScoring.verdict(points),
                points == null ? List.of() : points,
                turn.getFeedback(), turn.getImprovedAnswer());
    }

    private static List<CategoryScore> categories(List<Item> items) {
        return items.stream()
                .filter(item -> Objects.nonNull(item.finalScore()))
                .collect(Collectors.groupingBy(Item::category, LinkedHashMap::new, Collectors.toList()))
                .entrySet().stream()
                .map(entry -> new CategoryScore(entry.getKey(), entry.getValue().size(), entry.getValue().stream()
                        .map(Item::finalScore)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(entry.getValue().size()), 2, RoundingMode.HALF_UP)))
                .toList();
    }
}
