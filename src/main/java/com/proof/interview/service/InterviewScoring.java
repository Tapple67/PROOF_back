package com.proof.interview.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.proof.interview.entity.AnswerVerdict;
import com.proof.interview.entity.PointResult;
import com.proof.interview.entity.PointVerdict;

/** 포인트별 판정을 점수와 충족 여부로 바꾼다. 점수는 LLM이 아니라 여기서만 계산한다. */
public final class InterviewScoring {

    /** 충족 기준(%). 사람이 채점한 결과와 비교해 조정한다. */
    static final BigDecimal PASS_SCORE = BigDecimal.valueOf(70);

    private InterviewScoring() {
    }

    public static BigDecimal score(List<PointResult> points) {
        double average = points.stream().mapToDouble(point -> point.verdict().getScore()).average().orElse(0);
        return BigDecimal.valueOf(average * 100).setScale(2, RoundingMode.HALF_UP);
    }

    // 70% 이상이어도 틀린 설명이 있으면 보완 필요다.
    public static AnswerVerdict verdict(List<PointResult> points) {
        boolean wrong = points.stream().anyMatch(point -> point.verdict() == PointVerdict.WRONG);
        return !wrong && score(points).compareTo(PASS_SCORE) >= 0 ? AnswerVerdict.SATISFIED : AnswerVerdict.NEEDS_WORK;
    }

    // 꼬리 질문에서 다시 물을 포인트
    public static List<String> unmetPoints(List<PointResult> points) {
        return points.stream()
                .filter(point -> point.verdict() != PointVerdict.MET)
                .map(PointResult::point)
                .toList();
    }

    // 꼬리 질문의 답으로 나아진 포인트만 바꾼다. 꼬리 질문에서 틀리게 말했으면 오류로 남긴다.
    public static List<PointResult> merge(List<PointResult> first, List<PointResult> followUp) {
        if (followUp == null) {
            return first;
        }
        Map<String, PointResult> merged = new LinkedHashMap<>();
        first.forEach(point -> merged.put(point.point(), point));
        followUp.forEach(point -> merged.computeIfPresent(point.point(), (key, before) ->
                point.verdict() == PointVerdict.WRONG
                        || point.verdict().getScore() > before.verdict().getScore() ? point : before));
        return List.copyOf(merged.values());
    }
}
