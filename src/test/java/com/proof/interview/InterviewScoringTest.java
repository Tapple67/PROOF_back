package com.proof.interview;

import static com.proof.interview.entity.PointVerdict.MET;
import static com.proof.interview.entity.PointVerdict.MISSING;
import static com.proof.interview.entity.PointVerdict.PARTIAL;
import static com.proof.interview.entity.PointVerdict.WRONG;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.proof.interview.entity.AnswerVerdict;
import com.proof.interview.entity.PointResult;
import com.proof.interview.entity.PointVerdict;
import com.proof.interview.service.InterviewScoring;

class InterviewScoringTest {

    @Test
    void 충족은_1점_부분은_반점으로_평균을_낸다() {
        assertThat(InterviewScoring.score(points(MET, PARTIAL, MISSING))).isEqualByComparingTo("50");
        assertThat(InterviewScoring.verdict(points(MET, PARTIAL, MISSING))).isEqualTo(AnswerVerdict.NEEDS_WORK);
    }

    @Test
    void 칠십_퍼센트부터_충족이다() {
        PointVerdict[] seven = new PointVerdict[10];
        Arrays.fill(seven, 0, 7, MET);
        Arrays.fill(seven, 7, 10, MISSING);
        assertThat(InterviewScoring.verdict(points(seven))).isEqualTo(AnswerVerdict.SATISFIED);
        assertThat(InterviewScoring.verdict(points(MET, MET, MISSING))).isEqualTo(AnswerVerdict.NEEDS_WORK);
    }

    @Test
    void 점수가_높아도_틀린_설명이_있으면_보완_필요다() {
        assertThat(InterviewScoring.verdict(points(MET, MET, MET, MET, WRONG))).isEqualTo(AnswerVerdict.NEEDS_WORK);
    }

    @Test
    void 꼬리_질문은_나아진_포인트만_바꾸고_틀린_말은_남긴다() {
        List<PointResult> first = points(MET, PARTIAL, MISSING, WRONG, PARTIAL);
        List<PointResult> followUp = List.of(
                point(1, MISSING), point(2, MET), point(3, MET), point(4, WRONG));

        assertThat(InterviewScoring.merge(first, followUp)).extracting(PointResult::verdict)
                .containsExactly(MET, PARTIAL, MET, MET, WRONG);
        assertThat(InterviewScoring.merge(first, null)).isEqualTo(first);
    }

    private static List<PointResult> points(PointVerdict... verdicts) {
        return IntStream.range(0, verdicts.length).mapToObj(index -> point(index, verdicts[index])).toList();
    }

    private static PointResult point(int index, PointVerdict verdict) {
        return new PointResult("포인트" + index, verdict, null, null);
    }
}
