package com.proof.chatbot.service;

import com.proof.chatbot.dto.ChatDto.ChatRequest;
import com.proof.chatbot.dto.ChatDto.ChatResponse;
import com.proof.chatbot.dto.ChatDto.ChatTurn;
import com.proof.chatbot.dto.ChatDto.PythonChatResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);
    private static final int MAX_HISTORY = 10;

    private final RestClient pythonClient;
    private final ChatActionService chatActionService;

    public ChatService(
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String baseUrl,
            @Value("${proof.python.internal-api-key:${INTERNAL_API_KEY:}}") String internalApiKey,
            ChatActionService chatActionService) {

        this.chatActionService = chatActionService;

        // 첨삭(CoverLetterFeedbackService)과 같은 HTTP/1.1 설정
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(60));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory);

        if (!internalApiKey.isBlank()) {
            builder.defaultHeader("X-Internal-Key", internalApiKey);
        }

        this.pythonClient = builder.build();
    }

    public ChatResponse chat(LoginUser me, ChatRequest request) {
        List<ChatTurn> history = request.history() == null ? List.of() : request.history();
        if (history.size() > MAX_HISTORY) {
            history = history.subList(history.size() - MAX_HISTORY, history.size());
        }

        Map<String, Object> body = new HashMap<>();
        body.put("role", me.role().name());   // PERSONAL / COMPANY — 프론트가 바꿀 수 없음
        body.put("message", request.message().strip());
        body.put("history", history);
        body.put("page", request.page());

        PythonChatResponse response;
        try {
            response = pythonClient.post()
                    .uri("/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(PythonChatResponse.class);
        } catch (RestClientException exception) {
            log.warn("챗봇 요청 실패. userId={}, errorType={}",
                    me.userId(), exception.getClass().getSimpleName());
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "챗봇 서버에서 응답을 받지 못했어요.");
        }

        if (response == null || response.answer() == null || response.answer().isBlank()) {
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "챗봇 답변이 비어 있어요.");
        }

        List<String> suggestions = response.suggestions() == null ? List.of() : response.suggestions();

        // Python 은 할 작업만 고른다. 실행과 결과 문장은 여기서 만들고 Gemini 에 다시 보내지 않는다.
        if (response.action() != null) {
            return chatActionService.run(me, response.action(), request.page(), suggestions);
        }

        return new ChatResponse(
                response.answer(),
                suggestions,
                response.menus() == null ? List.of() : response.menus(),
                List.of(),
                null);
    }
}
