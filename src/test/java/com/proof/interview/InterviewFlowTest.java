package com.proof.interview;

import static com.proof.interview.entity.PointVerdict.MET;
import static com.proof.interview.entity.PointVerdict.MISSING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;

import com.proof.application.repository.ApplicationRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.interview.client.InterviewAiClient;
import com.proof.interview.client.InterviewAiClient.FeedbackItem;
import com.proof.interview.client.InterviewAiClient.FeedbackResponse;
import com.proof.interview.client.InterviewAiClient.GradeRequest;
import com.proof.interview.client.InterviewAiClient.GradeResponse;
import com.proof.interview.client.InterviewAiClient.GradedPoint;
import com.proof.interview.client.InterviewAiClient.PickedQuestion;
import com.proof.interview.client.InterviewAiClient.QuestionsRequest;
import com.proof.interview.client.InterviewAiClient.QuestionsResponse;
import com.proof.interview.client.InterviewAiException;
import com.proof.interview.dto.InterviewCreateRequest;
import com.proof.interview.dto.InterviewResultResponse;
import com.proof.interview.dto.InterviewStateResponse;
import com.proof.interview.dto.InterviewSummaryResponse;
import com.proof.interview.entity.AnswerVerdict;
import com.proof.interview.entity.InterviewKeyword;
import com.proof.interview.entity.InterviewStatus;
import com.proof.interview.entity.PointVerdict;
import com.proof.interview.repository.InterviewQuestionRepository;
import com.proof.interview.repository.MockInterviewRepository;
import com.proof.interview.repository.MockInterviewTurnRepository;
import com.proof.interview.service.InterviewEvents;
import com.proof.interview.service.InterviewProcessor;
import com.proof.interview.service.InterviewService;
import com.proof.interview.service.InterviewStates;
import com.proof.interview.service.InterviewWorker;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;

import jakarta.persistence.EntityManager;

/** 모의 면접 진행 (AI 응답은 가짜로 만들고, 뒤에서 도는 작업은 advance로 직접 부른다) */
class InterviewFlowTest extends IntegrationTestSupport {

    @Autowired
    private MockInterviewRepository interviews;
    @Autowired
    private MockInterviewTurnRepository turns;
    @Autowired
    private InterviewQuestionRepository questions;
    @Autowired
    private ApplicationRepository applications;
    @Autowired
    private InterviewEvents events;
    @Autowired
    private InterviewStates states;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private MockMvc mvc;

    private final InterviewAiClient ai = mock(InterviewAiClient.class);
    private final InterviewWorker worker = mock(InterviewWorker.class);

    private InterviewService service;
    private InterviewProcessor processor;
    private long userId;
    private long applicationId;
    private long analysisPostingId;
    private long jpaId;
    private long redisId;

    @BeforeEach
    void setUp() {
        service = new InterviewService(interviews, turns, applications, worker, events, states, transactionManager);
        processor = new InterviewProcessor(interviews, turns, questions, ai, events, states, transactionManager);

        userId = insertUser("interview@example.com", "면접", "PERSONAL", null, null);
        jdbc.update("INSERT INTO postings (org_name, title, status) VALUES ('테스트', '백엔드 개발자', 'OPEN')");
        analysisPostingId = lastId();
        jdbc.update("INSERT INTO analyses (user_id, posting_id, posting_version, version_ids, status)"
                + " VALUES (?, ?, 3, '[11, 12]'::jsonb, 'DONE')", userId, analysisPostingId);
        long analysisId = lastId();
        jdbc.update("INSERT INTO applications (posting_id, user_id, analysis_id) VALUES (?, ?, ?)",
                analysisPostingId, userId, analysisId);
        applicationId = lastId();
        jpaId = insertQuestion("TEST-JPA", "JPA");
        redisId = insertQuestion("TEST-REDIS", "Redis");
    }

    @Test
    void 지원_당시의_자료와_공고_버전으로_질문을_만든다() {
        long id = start(jpaId, redisId);

        ArgumentCaptor<QuestionsRequest> request = ArgumentCaptor.forClass(QuestionsRequest.class);
        verify(ai).createQuestions(request.capture());
        assertThat(request.getValue()).isEqualTo(new QuestionsRequest(List.of(11L, 12L), analysisPostingId, 3, 2));

        InterviewStateResponse state = service.state(userId, id);
        assertThat(state.status()).isEqualTo(InterviewStatus.IN_PROGRESS);
        assertThat(state.totalQuestions()).isEqualTo(2);
        assertThat(state.current().question()).isEqualTo("질문 " + jpaId);
        assertThat(state.notice()).isEqualTo("안내");
    }

    @Test
    void 부족하면_꼬리_질문을_한_번만_하고_끝나면_결과를_보여_준다() {
        long id = start(jpaId, redisId);
        grades(grade("해결 방법은요?", MET, MISSING));
        answer(id, "쿼리가 늘어요");

        InterviewStateResponse followUp = service.state(userId, id);
        assertThat(followUp.current().followUp()).isTrue();
        assertThat(followUp.current().questionNo()).isEqualTo(1);
        assertThat(followUp.current().question()).isEqualTo("해결 방법은요?");

        // 꼬리 질문에서도 부족하지만 다시 묻지 않는다.
        grades(grade("또 물어볼까요?", MISSING));
        answer(id, "모르겠어요");
        assertThat(service.state(userId, id).current().question()).isEqualTo("질문 " + redisId);
        ArgumentCaptor<GradeRequest> graded = ArgumentCaptor.forClass(GradeRequest.class);
        verify(ai, org.mockito.Mockito.times(2)).grade(graded.capture());
        assertThat(graded.getAllValues().get(1).keyPoints()).containsExactly("포인트2");
        assertThat(graded.getAllValues().get(1).needFollowUp()).isFalse();

        grades(grade("안 쓰는 질문", MET, MET));
        when(ai.writeFeedback(any())).thenReturn(new FeedbackResponse("총평",
                List.of(new FeedbackItem("피드백1", "보완1"), new FeedbackItem("피드백2", "보완2"))));
        answer(id, "메모리에 저장해요");

        assertThat(service.state(userId, id).status()).isEqualTo(InterviewStatus.COMPLETED);
        InterviewResultResponse result = service.result(userId, id);
        assertThat(result.overallFeedback()).isEqualTo("총평");
        assertThat(result.keywords()).containsExactly(new InterviewKeyword("JPA", "PORTFOLIO", "JPA로 조회"));
        assertThat(result.items()).extracting(InterviewResultResponse.Item::verdict)
                .containsExactly(AnswerVerdict.NEEDS_WORK, AnswerVerdict.SATISFIED);
        assertThat(result.items().get(0).followUp().answer()).isEqualTo("모르겠어요");
        assertThat(result.items().get(0).finalScore()).isEqualByComparingTo("50");
        assertThat(result.categories()).extracting(InterviewResultResponse.CategoryScore::category)
                .containsExactly("JPA", "Redis");
    }

    @Test
    void 꼬리_질문으로_보완하면_최종_점수가_오른다() {
        long id = start(jpaId);
        grades(grade("해결 방법은요?", MET, MISSING));
        answer(id, "쿼리가 늘어요");
        grades(grade(null, MET));
        answer(id, "한 번에 조회해요");

        InterviewResultResponse.Item item = service.result(userId, id).items().get(0);
        assertThat(item.firstScore()).isEqualByComparingTo("50");
        assertThat(item.finalScore()).isEqualByComparingTo("100");
        assertThat(item.verdict()).isEqualTo(AnswerVerdict.SATISFIED);
        // 피드백 생성이 실패해도(가짜 AI가 null을 줌) 결과는 직접 만든 답으로 채워진다.
        assertThat(item.improvedAnswer()).isEqualTo("기준 답");
    }

    @Test
    void 빈_답변은_AI를_부르지_않고_꼬리_질문_없이_넘어간다() {
        long id = start(jpaId, redisId);
        answer(id, "  ");
        verify(ai, never()).grade(any());
        assertThat(service.state(userId, id).current().questionNo()).isEqualTo(2);
    }

    @Test
    void 채점에_실패해도_진행하고_끝날_때_다시_채점한다() {
        long id = start(jpaId);
        when(ai.grade(any())).thenThrow(new InterviewAiException("실패", null)).thenReturn(grade(null, MET, MET));
        answer(id, "답변");
        assertThat(service.result(userId, id).items().get(0).finalScore()).isEqualByComparingTo("100");
    }

    @Test
    void 채점_중에는_점수를_숨기고_다른_답을_받지_않는다() {
        long id = start(jpaId, redisId);
        long turnId = service.state(userId, id).current().turnId();
        InterviewStateResponse state = service.answer(userId, id, turnId, "답변");

        assertThat(state.grading()).isTrue();
        assertThat(state.current()).isNull();
        assertError(() -> service.answer(userId, id, turnId, "또 답변"), ErrorCode.CONFLICT);
        assertError(() -> service.result(userId, id), ErrorCode.CONFLICT);
    }

    @Test
    void 중간에_끝내면_답한_것만_결과로_만들고_답이_없으면_취소한다() {
        long canceled = start(jpaId, redisId);
        assertThat(service.finish(userId, canceled).status()).isEqualTo(InterviewStatus.CANCELED);

        long id = start(jpaId, redisId);
        grades(grade(null, MET, MET));
        long turnId = service.state(userId, id).current().turnId();
        service.answer(userId, id, turnId, "답변");
        assertThat(service.finish(userId, id).status()).isEqualTo(InterviewStatus.FINISHING);
        processor.advance(id);
        assertThat(service.result(userId, id).items()).hasSize(1);
    }

    @Test
    void 질문을_만들지_못하면_이유를_알리고_다시_시작할_수_있다() {
        when(ai.createQuestions(any())).thenThrow(new InterviewAiException("자료가 없어요.", null));
        long id = service.create(userId, new InterviewCreateRequest(applicationId, null)).interviewId();
        processor.advance(id);

        InterviewStateResponse state = service.state(userId, id);
        assertThat(state.status()).isEqualTo(InterviewStatus.FAILED);
        assertThat(state.notice()).isEqualTo("자료가 없어요.");
        assertThat(service.create(userId, new InterviewCreateRequest(applicationId, null)).interviewId())
                .isNotEqualTo(id);
    }

    @Test
    void 진행_중인_면접이_있으면_이어서_한다() {
        long id = start(jpaId);
        assertThat(service.create(userId, new InterviewCreateRequest(applicationId, 5)).interviewId()).isEqualTo(id);
        assertThat(service.list(userId)).hasSize(1);
    }

    @Test
    void 서버가_꺼져_멈춘_면접을_찾는다() {
        long preparing = service.create(userId, new InterviewCreateRequest(applicationId, 1)).interviewId();
        assertThat(interviews.findUnfinishedIds()).contains(preparing);

        questionsAre(jpaId);
        processor.advance(preparing);
        assertThat(interviews.findUnfinishedIds()).doesNotContain(preparing);
        service.answer(userId, preparing, service.state(userId, preparing).current().turnId(), "답변");
        assertThat(interviews.findUnfinishedIds()).contains(preparing);
    }

    @Test
    void 남의_지원과_면접은_쓸_수_없다() {
        long id = start(jpaId);
        assertError(() -> service.create(PERSONAL_ID, new InterviewCreateRequest(applicationId, 5)), ErrorCode.NOT_FOUND);
        assertError(() -> service.state(PERSONAL_ID, id), ErrorCode.NOT_FOUND);
        assertError(() -> service.subscribe(PERSONAL_ID, id), ErrorCode.NOT_FOUND);
        assertError(() -> service.finish(PERSONAL_ID, id), ErrorCode.NOT_FOUND);
        assertError(() -> service.result(PERSONAL_ID, id), ErrorCode.NOT_FOUND);
    }

    @Test
    void 끝난_면접을_지우면_문답도_지워지고_다른_기록은_남는다() throws Exception {
        long kept = start(jpaId);
        service.finish(userId, kept);
        long id = start(jpaId, redisId);
        grades(grade("해결 방법은요?", MET, MISSING));
        answer(id, "쿼리가 늘어요");
        service.finish(userId, id);
        processor.advance(id);
        assertThat(service.state(userId, id).status()).isEqualTo(InterviewStatus.COMPLETED);
        entityManager.flush();
        entityManager.clear();

        mvc.perform(delete("/api/v1/mock-interviews/" + id)
                        .header("Authorization", bearer(userId, UserRole.PERSONAL, null)))
                .andExpect(status().isNoContent());
        entityManager.flush();

        assertThat(service.list(userId)).extracting(InterviewSummaryResponse::interviewId).containsExactly(kept);
        assertThat(turnCount(id)).isZero();
        assertThat(turnCount(kept)).isEqualTo(1);
        assertThat(questions.existsById(jpaId)).isTrue();
        assertThat(applications.existsById(applicationId)).isTrue();
    }

    @Test
    void 진행_중이거나_남의_면접은_지울_수_없다() {
        long id = service.create(userId, new InterviewCreateRequest(applicationId, 1)).interviewId();
        assertError(() -> service.delete(userId, id), ErrorCode.CONFLICT);
        questionsAre(jpaId);
        processor.advance(id);
        assertError(() -> service.delete(userId, id), ErrorCode.CONFLICT);

        service.finish(userId, id);
        assertError(() -> service.delete(PERSONAL_ID, id), ErrorCode.NOT_FOUND);
        assertThat(service.list(userId)).hasSize(1);
    }

    @Test
    void SSE로_연결하면_현재_상태를_바로_보낸다() throws Exception {
        long id = start(jpaId);
        entityManager.flush();
        mvc.perform(get("/api/v1/mock-interviews/" + id + "/events")
                        .header("Authorization", bearer(userId, UserRole.PERSONAL, null)))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(content().string(Matchers.containsString("event:state")))
                .andExpect(content().string(Matchers.containsString("\"status\":\"IN_PROGRESS\"")));
    }

    @Test
    void 개인_회원만_쓰고_잘못된_요청은_막는다() throws Exception {
        mvc.perform(get("/api/v1/mock-interviews")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/mock-interviews").header("Authorization", companyToken()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/mock-interviews").header("Authorization", personalToken())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"questionCount\": 11}"))
                .andExpect(status().isBadRequest());
    }

    private long start(Long... questionIds) {
        questionsAre(questionIds);
        long id = service.create(userId, new InterviewCreateRequest(applicationId, questionIds.length)).interviewId();
        processor.advance(id);
        return id;
    }

    private void questionsAre(Long... questionIds) {
        when(ai.createQuestions(any())).thenReturn(new QuestionsResponse(
                List.of(new InterviewKeyword("JPA", "PORTFOLIO", "JPA로 조회")),
                Stream.of(questionIds).map(id -> new PickedQuestion(id, "질문 " + id)).toList(), "안내"));
    }

    private void grades(GradeResponse response) {
        when(ai.grade(any())).thenReturn(response);
    }

    private static GradeResponse grade(String followUp, PointVerdict... verdicts) {
        return new GradeResponse(
                Stream.of(verdicts).map(verdict -> new GradedPoint(verdict, "근거", "설명")).toList(), followUp);
    }

    private void answer(long id, String answer) {
        service.answer(userId, id, service.state(userId, id).current().turnId(), answer);
        processor.advance(id);
    }

    private long insertQuestion(String code, String category) {
        jdbc.update("""
                INSERT INTO interview_questions (code, category, question, answer, keywords, key_points)
                VALUES (?, ?, '원본 질문', '기준 답', '["JPA"]'::jsonb, '["포인트1", "포인트2"]'::jsonb)
                """, code, category);
        return lastId();
    }

    private int turnCount(long interviewId) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM mock_interview_turns WHERE mock_interview_id = ?", Integer.class, interviewId);
    }

    private static void assertError(ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ProofException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
