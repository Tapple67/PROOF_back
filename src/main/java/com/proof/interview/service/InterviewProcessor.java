package com.proof.interview.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.proof.analysis.entity.Analysis;
import com.proof.interview.client.InterviewAiClient;
import com.proof.interview.client.InterviewAiClient.FeedbackItem;
import com.proof.interview.client.InterviewAiClient.FeedbackRequest;
import com.proof.interview.client.InterviewAiClient.FeedbackResponse;
import com.proof.interview.client.InterviewAiClient.FeedbackTurn;
import com.proof.interview.client.InterviewAiClient.GradeRequest;
import com.proof.interview.client.InterviewAiClient.GradeResponse;
import com.proof.interview.client.InterviewAiClient.GradedPoint;
import com.proof.interview.client.InterviewAiClient.PickedQuestion;
import com.proof.interview.client.InterviewAiClient.QuestionsRequest;
import com.proof.interview.client.InterviewAiClient.QuestionsResponse;
import com.proof.interview.client.InterviewAiException;
import com.proof.interview.entity.AnswerVerdict;
import com.proof.interview.entity.InterviewQuestion;
import com.proof.interview.entity.InterviewStatus;
import com.proof.interview.entity.MockInterview;
import com.proof.interview.entity.MockInterviewTurn;
import com.proof.interview.entity.PointResult;
import com.proof.interview.entity.PointVerdict;
import com.proof.interview.entity.TurnStatus;
import com.proof.interview.repository.InterviewQuestionRepository;
import com.proof.interview.repository.MockInterviewRepository;
import com.proof.interview.repository.MockInterviewTurnRepository;

/**
 * 면접의 AI 작업 — 질문 생성 → 답변 채점(꼬리 질문) → 최종 피드백.
 * <p>저장된 상태만 보고 할 일을 정하므로, 서버가 꺼졌다 켜져도 advance를 다시 부르면 이어서 진행한다.
 * AI 응답을 기다리는 동안에는 DB 트랜잭션을 잡아 두지 않는다.
 */
@Service
public class InterviewProcessor {

    private static final Logger log = LoggerFactory.getLogger(InterviewProcessor.class);
    private static final String UNEXPECTED = "면접 질문을 만들지 못했어요. 잠시 뒤 다시 시도해 주세요.";

    private final MockInterviewRepository interviews;
    private final MockInterviewTurnRepository turns;
    private final InterviewQuestionRepository questions;
    private final InterviewAiClient ai;
    private final InterviewEvents events;
    private final InterviewStates states;
    private final TransactionTemplate transaction;

    public InterviewProcessor(
            MockInterviewRepository interviews,
            MockInterviewTurnRepository turns,
            InterviewQuestionRepository questions,
            InterviewAiClient ai,
            InterviewEvents events,
            InterviewStates states,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.turns = turns;
        this.questions = questions;
        this.ai = ai;
        this.events = events;
        this.states = states;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** 채점에 필요한 값만 꺼내 둔 문답 */
    private record GradingTask(
            Long turnId, String question, String referenceAnswer, List<String> keyPoints, String answer,
            boolean followUp) {
    }

    private record Graded(List<PointResult> points, String followUp) {
    }

    /** 최종 피드백 대상 (원래 질문 기준) */
    private record FeedbackTask(Long turnId, FeedbackTurn turn) {
    }

    public void advance(Long interviewId) {
        if (statusOf(interviewId) == InterviewStatus.PREPARING) {
            prepare(interviewId);
            publish(interviewId);
            return;
        }

        for (GradingTask task : gradingTasks(interviewId, TurnStatus.ANSWERED)) {
            saveGrade(interviewId, task, grade(interviewId, task));
            publish(interviewId);
        }

        if (statusOf(interviewId) == InterviewStatus.FINISHING) {
            finish(interviewId);
            publish(interviewId);
        }
    }

    private InterviewStatus statusOf(Long interviewId) {
        return interviews.findById(interviewId).map(MockInterview::getStatus).orElse(null);
    }

    private void publish(Long interviewId) {
        events.publish(interviewId, () -> states.read(interviewId));
    }

    // ---------------------------------------------------------------- 질문 생성
    private void prepare(Long interviewId) {
        try {
            QuestionsRequest request = transaction.execute(status -> questionsRequest(interviewId));
            QuestionsResponse response = ai.createQuestions(request);
            transaction.executeWithoutResult(status -> saveQuestions(interviewId, response));
        } catch (InterviewAiException exception) {
            log.warn("면접 질문 생성 실패: interviewId={}, reason={}", interviewId, exception.getMessage());
            fail(interviewId, exception.getMessage());
        } catch (RuntimeException exception) {
            log.error("면접 질문 저장 실패: interviewId={}", interviewId, exception);
            fail(interviewId, UNEXPECTED);
        }
    }

    // 지원서에 고정된 분석에서 제출 당시의 자료 버전과 공고 버전을 가져온다.
    private QuestionsRequest questionsRequest(Long interviewId) {
        MockInterview interview = interviews.findById(interviewId).orElseThrow();
        Analysis analysis = interview.getApplication().getAnalysis();
        return new QuestionsRequest(
                List.copyOf(analysis.getVersionIds()), analysis.getPosting().getId(),
                analysis.getPostingVersion(), interview.getQuestionCount());
    }

    private void saveQuestions(Long interviewId, QuestionsResponse response) {
        MockInterview interview = interviews.findForUpdate(interviewId).orElseThrow();
        if (interview.getStatus() != InterviewStatus.PREPARING) {
            return;
        }
        Map<Long, InterviewQuestion> originals = questions
                .findAllById(response.questions().stream().map(PickedQuestion::questionId).toList()).stream()
                .collect(Collectors.toMap(InterviewQuestion::getId, Function.identity()));

        List<MockInterviewTurn> created = new ArrayList<>();
        for (PickedQuestion picked : response.questions()) {
            InterviewQuestion original = originals.get(picked.questionId());
            if (original == null || original.getKeyPoints().isEmpty()) {
                continue;
            }
            String text = picked.text() == null || picked.text().isBlank()
                    ? original.getQuestion() : picked.text().strip();
            created.add(MockInterviewTurn.first(interview, original, created.size() + 1, text));
        }
        if (created.isEmpty()) {
            interview.fail(UNEXPECTED);
            return;
        }
        turns.saveAll(created);
        interview.start(response.keywords() == null ? List.of() : response.keywords(), response.notice());
    }

    private void fail(Long interviewId, String reason) {
        transaction.executeWithoutResult(status -> interviews.findForUpdate(interviewId)
                .filter(interview -> interview.getStatus() == InterviewStatus.PREPARING)
                .ifPresent(interview -> interview.fail(reason)));
    }

    // ---------------------------------------------------------------- 채점
    private List<GradingTask> gradingTasks(Long interviewId, TurnStatus turnStatus) {
        return transaction.execute(status -> turns.findAllByInterview_IdOrderByTurnNo(interviewId).stream()
                .filter(turn -> turn.getStatus() == turnStatus && turn.getResult() == null)
                .map(turn -> new GradingTask(
                        turn.getId(), turn.getQuestionText(), turn.getQuestion().getAnswer(),
                        turn.getKeyPoints(), turn.getAnswerText(), turn.isFollowUp()))
                .toList());
    }

    // 채점하지 못하면 null. 면접은 멈추지 않고 다음 질문으로 넘어간다.
    private Graded grade(Long interviewId, GradingTask task) {
        if (task.answer().isBlank()) {
            return new Graded(task.keyPoints().stream()
                    .map(point -> new PointResult(point, PointVerdict.MISSING, null, null))
                    .toList(), null);
        }
        try {
            GradeResponse response = ai.grade(new GradeRequest(
                    task.question(), task.referenceAnswer(), task.keyPoints(), task.answer(), !task.followUp()));
            List<PointResult> points = IntStream.range(0, task.keyPoints().size())
                    .mapToObj(index -> {
                        GradedPoint point = response.points().get(index);
                        return new PointResult(
                                task.keyPoints().get(index), point.verdict(), point.quote(), point.note());
                    })
                    .toList();
            return new Graded(points, response.followUp());
        } catch (RuntimeException exception) {
            log.warn("면접 답변 채점 실패: interviewId={}, turnId={}, errorType={}",
                    interviewId, task.turnId(), exception.getClass().getSimpleName());
            return null;
        }
    }

    private void saveGrade(Long interviewId, GradingTask task, Graded graded) {
        transaction.executeWithoutResult(status -> {
            MockInterview interview = interviews.findForUpdate(interviewId).orElseThrow();
            MockInterviewTurn turn = turns.findById(task.turnId()).orElseThrow();
            if (graded == null) {
                turn.skipGrading();
            } else {
                applyGrade(turn, graded);
            }

            // 채점하는 동안 지원자가 면접을 끝냈으면 다음 질문을 만들지 않는다.
            if (interview.getStatus() != InterviewStatus.IN_PROGRESS) {
                return;
            }
            if (needsFollowUp(turn, graded)) {
                turns.save(MockInterviewTurn.followUp(
                        turn, graded.followUp().strip(), InterviewScoring.unmetPoints(graded.points())));
                return;
            }
            boolean remaining = turns.findAllByInterview_IdOrderByTurnNo(interviewId).stream()
                    .anyMatch(other -> other.getStatus() == TurnStatus.WAITING);
            if (!remaining) {
                interview.beginFinishing();
            }
        });
    }

    private static void applyGrade(MockInterviewTurn turn, Graded graded) {
        turn.grade(graded.points(), InterviewScoring.score(graded.points()), InterviewScoring.verdict(graded.points()));
    }

    // 꼬리 질문은 원래 질문의 답이 부족할 때 한 번만 한다.
    private static boolean needsFollowUp(MockInterviewTurn turn, Graded graded) {
        return graded != null && !turn.isFollowUp()
                && turn.getVerdict() == AnswerVerdict.NEEDS_WORK
                && graded.followUp() != null && !graded.followUp().isBlank();
    }

    // ---------------------------------------------------------------- 최종 피드백
    private void finish(Long interviewId) {
        // 진행 중에 채점하지 못한 답변을 한 번 더 채점한다.
        for (GradingTask task : gradingTasks(interviewId, TurnStatus.DONE)) {
            Graded graded = grade(interviewId, task);
            if (graded != null) {
                transaction.executeWithoutResult(status ->
                        applyGrade(turns.findById(task.turnId()).orElseThrow(), graded));
            }
        }

        List<FeedbackTask> tasks = transaction.execute(status -> feedbackTasks(interviewId));
        FeedbackResponse response = null;
        if (!tasks.isEmpty()) {
            try {
                response = ai.writeFeedback(new FeedbackRequest(tasks.stream().map(FeedbackTask::turn).toList()));
            } catch (RuntimeException exception) {
                log.warn("면접 피드백 생성 실패: interviewId={}, errorType={}",
                        interviewId, exception.getClass().getSimpleName());
            }
        }
        FeedbackResponse feedback = response;
        transaction.executeWithoutResult(status -> saveFeedback(interviewId, tasks, feedback));
    }

    private List<FeedbackTask> feedbackTasks(Long interviewId) {
        List<MockInterviewTurn> all = turns.findAllByInterview_IdOrderByTurnNo(interviewId);
        Map<Long, MockInterviewTurn> followUps = all.stream()
                .filter(turn -> turn.isFollowUp() && turn.getStatus() == TurnStatus.DONE)
                .collect(Collectors.toMap(turn -> turn.getParent().getId(), Function.identity()));
        return all.stream()
                .filter(turn -> !turn.isFollowUp() && turn.getResult() != null)
                .map(turn -> {
                    MockInterviewTurn followUp = followUps.get(turn.getId());
                    return new FeedbackTask(turn.getId(), new FeedbackTurn(
                            turn.getQuestion().getCategory(), turn.getQuestionText(), turn.getQuestion().getAnswer(),
                            InterviewScoring.merge(turn.getResult(), followUp == null ? null : followUp.getResult()),
                            turn.getAnswerText(),
                            followUp == null ? null : followUp.getQuestionText(),
                            followUp == null ? null : followUp.getAnswerText()));
                })
                .toList();
    }

    // 피드백 생성에 실패해도 점수와 판정은 볼 수 있게, 채점 결과와 직접 만든 답으로 채운다.
    private void saveFeedback(Long interviewId, List<FeedbackTask> tasks, FeedbackResponse response) {
        MockInterview interview = interviews.findForUpdate(interviewId).orElseThrow();
        if (interview.getStatus() != InterviewStatus.FINISHING) {
            return;
        }
        for (int index = 0; index < tasks.size(); index++) {
            FeedbackTask task = tasks.get(index);
            FeedbackItem item = response == null ? null : response.items().get(index);
            MockInterviewTurn turn = turns.findById(task.turnId()).orElseThrow();
            turn.writeFeedback(
                    item == null || item.feedback() == null ? basicFeedback(task.turn().points()) : item.feedback(),
                    item == null || item.improvedAnswer() == null
                            ? task.turn().referenceAnswer() : item.improvedAnswer());
        }
        interview.complete(response == null ? null : response.overall());
    }

    private static String basicFeedback(List<PointResult> points) {
        String unmet = points.stream()
                .filter(point -> point.verdict() != PointVerdict.MET)
                .map(point -> Objects.requireNonNullElse(point.note(), point.point()))
                .collect(Collectors.joining("\n- ", "- ", ""));
        return points.stream().allMatch(point -> point.verdict() == PointVerdict.MET)
                ? "핵심 내용을 모두 설명했어요." : "더 설명하면 좋은 내용이에요.\n" + unmet;
    }
}
