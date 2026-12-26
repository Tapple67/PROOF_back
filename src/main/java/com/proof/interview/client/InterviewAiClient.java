package com.proof.interview.client;

import java.util.List;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.proof.interview.entity.InterviewKeyword;
import com.proof.interview.entity.PointResult;
import com.proof.interview.entity.PointVerdict;

/** Python AI 서버의 면접 API 호출 — 질문 생성 · 채점 · 최종 피드백 · 음성 변환 */
@Component
public class InterviewAiClient {

    private static final String FAILED = "AI 서버에서 응답을 받지 못했어요. 잠시 뒤 다시 시도해 주세요.";

    private final RestClient pythonClient;

    public InterviewAiClient(@Qualifier("pythonClient") RestClient pythonClient) {
        this.pythonClient = pythonClient;
    }

    // ---- 질문 생성: POST /interview/questions
    public record QuestionsRequest(
            @JsonProperty("version_ids") List<Long> versionIds,
            @JsonProperty("posting_id") Long postingId,
            @JsonProperty("posting_version") Integer postingVersion,
            @JsonProperty("count") int count) {
    }

    /** notice는 자기소개서나 포트폴리오가 없을 때의 안내 (없으면 null) */
    public record QuestionsResponse(List<InterviewKeyword> keywords, List<PickedQuestion> questions, String notice) {
    }

    /** questionId는 원본 질문, text는 자료의 맥락을 넣은 질문 */
    public record PickedQuestion(@JsonProperty("question_id") Long questionId, String text) {
    }

    // ---- 채점: POST /interview/grade
    public record GradeRequest(
            String question,
            @JsonProperty("reference_answer") String referenceAnswer,
            @JsonProperty("key_points") List<String> keyPoints,
            String answer,
            @JsonProperty("need_follow_up") boolean needFollowUp) {
    }

    /** points는 key_points와 같은 순서 · 같은 개수 */
    public record GradeResponse(List<GradedPoint> points, @JsonProperty("follow_up") String followUp) {
    }

    public record GradedPoint(PointVerdict verdict, String quote, String note) {
    }

    // ---- 최종 피드백: POST /interview/feedback
    public record FeedbackRequest(List<FeedbackTurn> turns) {
    }

    public record FeedbackTurn(
            String category,
            String question,
            @JsonProperty("reference_answer") String referenceAnswer,
            List<PointResult> points,
            String answer,
            @JsonProperty("follow_up_question") String followUpQuestion,
            @JsonProperty("follow_up_answer") String followUpAnswer) {
    }

    /** items는 turns와 같은 순서 · 같은 개수 */
    public record FeedbackResponse(String overall, List<FeedbackItem> items) {
    }

    public record FeedbackItem(String feedback, @JsonProperty("improved_answer") String improvedAnswer) {
    }

    // ---- 질문 읽어 주기: POST /interview/speech
    public record SpeechRequest(String text) {
    }

    // ---- 답변 받아쓰기: POST /interview/transcription (본문은 녹음 파일 그대로)
    public record TranscriptionResponse(String text) {
    }

    private record PythonError(String detail) {
    }

    public QuestionsResponse createQuestions(QuestionsRequest request) {
        QuestionsResponse response = post("/interview/questions", request, QuestionsResponse.class);
        if (response.questions() == null || response.questions().isEmpty()) {
            throw new InterviewAiException("자료의 키워드에 맞는 면접 질문을 찾지 못했어요.", null);
        }
        return response;
    }

    public GradeResponse grade(GradeRequest request) {
        GradeResponse response = post("/interview/grade", request, GradeResponse.class);
        if (response.points() == null || response.points().size() != request.keyPoints().size()
                || response.points().stream().anyMatch(point -> point == null || point.verdict() == null)) {
            throw new InterviewAiException(FAILED, null);
        }
        return response;
    }

    public FeedbackResponse writeFeedback(FeedbackRequest request) {
        FeedbackResponse response = post("/interview/feedback", request, FeedbackResponse.class);
        if (response.items() == null || response.items().size() != request.turns().size()) {
            throw new InterviewAiException(FAILED, null);
        }
        return response;
    }

    /** 질문을 읽은 WAV 음성 */
    public byte[] speak(String text) {
        return post("/interview/speech", new SpeechRequest(text), byte[].class);
    }

    /** 녹음한 답변을 받아쓴 글. 말소리가 없으면 빈 글 */
    public String transcribe(byte[] audio, MediaType audioType) {
        String text = post("/interview/transcription", audioType, audio, TranscriptionResponse.class).text();
        if (text == null) {
            throw new InterviewAiException(FAILED, null);
        }
        return text.strip();
    }

    private <T> T post(String uri, Object body, Class<T> type) {
        return post(uri, MediaType.APPLICATION_JSON, body, type);
    }

    private <T> T post(String uri, MediaType contentType, Object body, Class<T> type) {
        try {
            T response = pythonClient.post()
                    .uri(uri)
                    .contentType(contentType)
                    .body(body)
                    .retrieve()
                    .body(type);
            if (response == null) {
                throw new InterviewAiException(FAILED, null);
            }
            return response;
        } catch (RestClientResponseException exception) {
            throw new InterviewAiException(messageOf(exception), exception);
        } catch (RestClientException exception) {
            throw new InterviewAiException(FAILED, exception);
        }
    }

    // 자료나 질문이 없다는 안내(404 · 409)만 그대로 보여 주고, 나머지 오류 내용은 숨긴다.
    private static String messageOf(RestClientResponseException exception) {
        if (exception.getStatusCode().isSameCodeAs(HttpStatus.NOT_FOUND)
                || exception.getStatusCode().isSameCodeAs(HttpStatus.CONFLICT)) {
            try {
                PythonError error = exception.getResponseBodyAs(PythonError.class);
                if (error != null && error.detail() != null && !error.detail().isBlank()) {
                    return error.detail();
                }
            } catch (RuntimeException ignored) {
                return FAILED;
            }
        }
        return FAILED;
    }
}
