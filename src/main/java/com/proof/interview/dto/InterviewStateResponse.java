package com.proof.interview.dto;

import java.util.Comparator;
import java.util.List;

import com.proof.interview.entity.InterviewStatus;
import com.proof.interview.entity.MockInterview;
import com.proof.interview.entity.MockInterviewTurn;
import com.proof.interview.entity.TurnStatus;

/**
 * 면접 진행 상태 (조회 · SSE 공통). 점수와 판정은 면접이 끝날 때까지 넣지 않는다.
 *
 * @param grading 제출한 답변을 채점하는 중 (current는 null)
 * @param current 지금 답할 질문
 * @param history 이미 답한 문답
 */
public record InterviewStateResponse(
        Long interviewId, String postingTitle, InterviewStatus status, String notice,
        int totalQuestions, boolean grading, Question current, List<Answered> history) {

    public record Question(Long turnId, int questionNo, boolean followUp, String question) {
    }

    public record Answered(Long turnId, int questionNo, boolean followUp, String question, String answer) {
    }

    /** turns는 순번 순서 */
    public static InterviewStateResponse of(MockInterview interview, List<MockInterviewTurn> turns) {
        boolean grading = turns.stream().anyMatch(turn -> turn.getStatus() == TurnStatus.ANSWERED);
        Question current = grading || interview.getStatus() != InterviewStatus.IN_PROGRESS ? null : turns.stream()
                .filter(turn -> turn.getStatus() == TurnStatus.WAITING)
                .findFirst()
                .map(turn -> new Question(
                        turn.getId(), turn.getQuestionNo(), turn.isFollowUp(), turn.getQuestionText()))
                .orElse(null);
        List<Answered> history = turns.stream()
                .filter(turn -> turn.getStatus() != TurnStatus.WAITING)
                .map(turn -> new Answered(turn.getId(), turn.getQuestionNo(), turn.isFollowUp(),
                        turn.getQuestionText(), turn.getAnswerText()))
                .toList();
        int total = turns.stream().map(MockInterviewTurn::getQuestionNo).max(Comparator.naturalOrder())
                .orElse(interview.getQuestionCount());
        return new InterviewStateResponse(
                interview.getId(), interview.getApplication().getPosting().getTitle(), interview.getStatus(),
                interview.getNotice(), total, grading, current, history);
    }

    public boolean ended() {
        return status == InterviewStatus.COMPLETED || status == InterviewStatus.CANCELED
                || status == InterviewStatus.FAILED;
    }
}
