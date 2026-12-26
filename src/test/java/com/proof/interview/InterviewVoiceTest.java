package com.proof.interview;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.proof.interview.client.InterviewAiClient;
import com.proof.interview.client.InterviewAiException;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;

/** 모의 면접 음성 — 질문 읽어 주기와 답변 받아쓰기 (AI 응답은 가짜) */
class InterviewVoiceTest extends IntegrationTestSupport {

    private static final byte[] AUDIO = {1, 2, 3};
    private static final MediaType WEBM = MediaType.parseMediaType("audio/webm");

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private InterviewAiClient ai;

    private long userId;
    private String turnsUrl;
    private long currentTurnId;
    private long nextTurnId;

    @BeforeEach
    void setUp() {
        userId = insertUser("voice@example.com", "음성", "PERSONAL", null, null);
        jdbc.update("INSERT INTO postings (org_name, title, status) VALUES ('테스트', '백엔드 개발자', 'OPEN')");
        long postingId = lastId();
        jdbc.update("INSERT INTO analyses (user_id, posting_id, posting_version, version_ids, status)"
                + " VALUES (?, ?, 1, '[1]'::jsonb, 'DONE')", userId, postingId);
        long analysisId = lastId();
        jdbc.update("INSERT INTO applications (posting_id, user_id, analysis_id) VALUES (?, ?, ?)",
                postingId, userId, analysisId);
        long applicationId = lastId();
        jdbc.update("""
                INSERT INTO interview_questions (code, category, question, answer, keywords, key_points)
                VALUES ('VOICE-1', 'JPA', '원본 질문', '기준 답', '["JPA"]'::jsonb, '["포인트"]'::jsonb)
                """);
        long questionId = lastId();
        jdbc.update("INSERT INTO mock_interviews (application_id, question_count, status) VALUES (?, 2, 'IN_PROGRESS')",
                applicationId);
        long interviewId = lastId();
        currentTurnId = insertTurn(interviewId, questionId, 1, "지금 질문");
        nextTurnId = insertTurn(interviewId, questionId, 3, "다음 질문");
        turnsUrl = "/api/v1/mock-interviews/" + interviewId + "/turns/";
    }

    @Test
    void 지금_질문을_음성으로_돌려준다() throws Exception {
        when(ai.speak("지금 질문")).thenReturn(AUDIO);
        speech(currentTurnId, token())
                .andExpect(status().isOk())
                .andExpect(content().contentType("audio/wav"))
                .andExpect(content().bytes(AUDIO));
    }

    @Test
    void 아직_나오지_않은_질문은_들려주지_않는다() throws Exception {
        speech(nextTurnId, token()).andExpect(status().isConflict());
        verify(ai, never()).speak(any());
    }

    @Test
    void 녹음을_글로_바꾸고_답변으로_제출하지는_않는다() throws Exception {
        when(ai.transcribe(AUDIO, WEBM)).thenReturn("받아쓴 답변");
        transcribe(currentTurnId, token(), "audio/webm;codecs=opus", AUDIO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.text").value("받아쓴 답변"));
        speech(currentTurnId, token()).andExpect(status().isOk());
    }

    @Test
    void 비었거나_음성이_아닌_파일과_지난_질문은_받지_않는다() throws Exception {
        mvc.perform(multipart(turnsUrl + currentTurnId + "/transcription").header("Authorization", token()))
                .andExpect(status().isBadRequest());
        transcribe(currentTurnId, token(), "audio/webm", new byte[0]).andExpect(status().isBadRequest());
        transcribe(currentTurnId, token(), "image/png", AUDIO).andExpect(status().isBadRequest());
        transcribe(currentTurnId, token(), null, AUDIO).andExpect(status().isBadRequest());
        transcribe(nextTurnId, token(), "audio/webm", AUDIO).andExpect(status().isConflict());
        verify(ai, never()).transcribe(any(), any());
    }

    @Test
    void AI가_실패하면_다시_시도하라고_알린다() throws Exception {
        when(ai.speak(any())).thenThrow(new InterviewAiException("실패", null));
        when(ai.transcribe(any(), any())).thenThrow(new InterviewAiException("실패", null));
        speech(currentTurnId, token())
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("VOICE_FAILED"));
        transcribe(currentTurnId, token(), "audio/mp4", AUDIO).andExpect(status().isServiceUnavailable());
    }

    @Test
    void 남의_면접과_기업_회원은_쓸_수_없다() throws Exception {
        speech(currentTurnId, personalToken()).andExpect(status().isNotFound());
        transcribe(currentTurnId, personalToken(), "audio/webm", AUDIO).andExpect(status().isNotFound());
        speech(currentTurnId, companyToken()).andExpect(status().isForbidden());
    }

    private ResultActions speech(long turnId, String token) throws Exception {
        return mvc.perform(get(turnsUrl + turnId + "/speech").header("Authorization", token));
    }

    private ResultActions transcribe(long turnId, String token, String type, byte[] audio) throws Exception {
        return mvc.perform(multipart(turnsUrl + turnId + "/transcription")
                .file(new MockMultipartFile("audio", "answer", type, audio)).header("Authorization", token));
    }

    private String token() {
        return bearer(userId, UserRole.PERSONAL, null);
    }

    private long insertTurn(long interviewId, long questionId, int turnNo, String question) {
        jdbc.update("INSERT INTO mock_interview_turns (mock_interview_id, question_id, turn_no, question_text, key_points)"
                + " VALUES (?, ?, ?, ?, '[\"포인트\"]'::jsonb)", interviewId, questionId, turnNo, question);
        return lastId();
    }
}
