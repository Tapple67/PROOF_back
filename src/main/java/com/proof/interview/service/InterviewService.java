package com.proof.interview.service;

import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.proof.application.entity.Application;
import com.proof.application.repository.ApplicationRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.interview.dto.InterviewCreateRequest;
import com.proof.interview.dto.InterviewResultResponse;
import com.proof.interview.dto.InterviewStateResponse;
import com.proof.interview.dto.InterviewSummaryResponse;
import com.proof.interview.entity.InterviewStatus;
import com.proof.interview.entity.MockInterview;
import com.proof.interview.entity.MockInterviewTurn;
import com.proof.interview.entity.TurnStatus;
import com.proof.interview.repository.MockInterviewRepository;
import com.proof.interview.repository.MockInterviewTurnRepository;

/** 모의 면접 진행 — 지원자 본인의 요청을 확인해 저장하고, AI 작업은 InterviewWorker에 맡긴다. */
@Service
public class InterviewService {

    private static final int DEFAULT_QUESTION_COUNT = 5;
    private static final Set<InterviewStatus> ACTIVE =
            Set.of(InterviewStatus.PREPARING, InterviewStatus.IN_PROGRESS, InterviewStatus.FINISHING);

    private final MockInterviewRepository interviews;
    private final MockInterviewTurnRepository turns;
    private final ApplicationRepository applications;
    private final InterviewWorker worker;
    private final InterviewEvents events;
    private final InterviewStates states;
    private final TransactionTemplate transaction;

    public InterviewService(
            MockInterviewRepository interviews,
            MockInterviewTurnRepository turns,
            ApplicationRepository applications,
            InterviewWorker worker,
            InterviewEvents events,
            InterviewStates states,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.turns = turns;
        this.applications = applications;
        this.worker = worker;
        this.events = events;
        this.states = states;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    // 이미 진행 중인 면접이 있으면 새로 만들지 않고 그 면접을 이어서 한다.
    public InterviewStateResponse create(Long userId, InterviewCreateRequest request) {
        Long applicationId = request.applicationId();
        Application application = applications.findByIdAndUser_Id(applicationId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND, "지원 내역을 찾을 수 없어요."));

        Long activeId = activeId(applicationId);
        if (activeId != null) {
            return states.read(activeId);
        }

        int count = request.questionCount() == null ? DEFAULT_QUESTION_COUNT : request.questionCount();
        Long interviewId;
        try {
            interviewId = transaction.execute(status ->
                    interviews.saveAndFlush(MockInterview.create(application, count)).getId());
        } catch (DataIntegrityViolationException exception) {
            // 시작 버튼을 동시에 두 번 누른 경우
            activeId = activeId(applicationId);
            if (activeId == null) {
                throw exception;
            }
            return states.read(activeId);
        }
        worker.advance(interviewId);
        return states.read(interviewId);
    }

    private Long activeId(Long applicationId) {
        return interviews.findFirstByApplication_IdAndStatusIn(applicationId, ACTIVE)
                .map(MockInterview::getId)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<InterviewSummaryResponse> list(Long userId) {
        return interviews.findAllByApplication_User_IdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(InterviewSummaryResponse::from)
                .toList();
    }

    public InterviewStateResponse state(Long userId, Long interviewId) {
        requireOwned(userId, interviewId);
        return states.read(interviewId);
    }

    public SseEmitter subscribe(Long userId, Long interviewId) {
        requireOwned(userId, interviewId);
        return events.subscribe(interviewId, () -> states.read(interviewId));
    }

    public InterviewStateResponse answer(Long userId, Long interviewId, Long turnId, String answer) {
        requireOwned(userId, interviewId);
        transaction.executeWithoutResult(status -> {
            MockInterview interview = interviews.findForUpdate(interviewId).orElseThrow();
            InterviewStateResponse current = InterviewStateResponse.of(
                    interview, turns.findAllByInterview_IdOrderByTurnNo(interviewId));
            // 같은 답을 두 번 보내거나 지난 질문에 답하는 요청을 막는다.
            if (current.current() == null || !current.current().turnId().equals(turnId)) {
                throw new ProofException(ErrorCode.CONFLICT, "지금 답할 수 있는 질문이 아니에요.");
            }
            turns.findById(turnId).orElseThrow().answer(answer.strip());
        });
        return changed(interviewId, true);
    }

    // 남은 질문을 건너뛰고 지금까지 답한 내용으로 결과를 만든다. 답이 없으면 취소한다.
    public InterviewStateResponse finish(Long userId, Long interviewId) {
        requireOwned(userId, interviewId);
        boolean startNow = Boolean.TRUE.equals(transaction.execute(status -> {
            MockInterview interview = interviews.findForUpdate(interviewId).orElseThrow();
            if (interview.getStatus() != InterviewStatus.IN_PROGRESS) {
                throw new ProofException(ErrorCode.CONFLICT, "진행 중인 면접이 아니에요.");
            }
            List<MockInterviewTurn> all = turns.findAllByInterview_IdOrderByTurnNo(interviewId);
            if (all.stream().allMatch(turn -> turn.getStatus() == TurnStatus.WAITING)) {
                interview.cancel();
                return false;
            }
            interview.beginFinishing();
            // 채점 중이면 그 작업이 끝나면서 결과까지 이어서 만든다.
            return all.stream().noneMatch(turn -> turn.getStatus() == TurnStatus.ANSWERED);
        }));
        return changed(interviewId, startNow);
    }

    @Transactional(readOnly = true)
    public InterviewResultResponse result(Long userId, Long interviewId) {
        MockInterview interview = requireOwned(userId, interviewId);
        if (interview.getStatus() != InterviewStatus.COMPLETED) {
            throw new ProofException(ErrorCode.CONFLICT, "아직 결과가 준비되지 않았어요.");
        }
        return InterviewResultResponse.of(interview, turns.findAllByInterview_IdOrderByTurnNo(interviewId));
    }

    // 진행 중인 면접은 뒤에서 질문 생성이나 채점이 돌고 있을 수 있어 지우지 않는다. 문답은 DB가 함께 지운다.
    public void delete(Long userId, Long interviewId) {
        requireOwned(userId, interviewId);
        transaction.executeWithoutResult(status -> interviews.findForUpdate(interviewId).ifPresent(interview -> {
            if (ACTIVE.contains(interview.getStatus())) {
                throw new ProofException(ErrorCode.CONFLICT, "진행 중인 면접은 끝낸 뒤에 삭제할 수 있어요.");
            }
            interviews.delete(interview);
        }));
    }

    private MockInterview requireOwned(Long userId, Long interviewId) {
        return interviews.findByIdAndApplication_User_Id(interviewId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND, "면접을 찾을 수 없어요."));
    }

    private InterviewStateResponse changed(Long interviewId, boolean startWork) {
        events.publish(interviewId, () -> states.read(interviewId));
        InterviewStateResponse state = states.read(interviewId);
        if (startWork) {
            worker.advance(interviewId);
        }
        return state;
    }
}
