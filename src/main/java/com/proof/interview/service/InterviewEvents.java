package com.proof.interview.service;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.proof.interview.dto.InterviewStateResponse;

/**
 * 면접 화면에 열린 SSE 연결을 모아 상태를 보낸다.
 * <p>바뀐 부분이 아니라 항상 전체 상태를 보내므로, 끊겼다가 다시 연결해도 놓치는 내용이 없다.
 * 연결은 이 서버의 메모리에만 있다 (서버를 여러 대로 늘리면 Redis 등으로 전달해야 한다).
 */
@Component
public class InterviewEvents {

    private static final long TIMEOUT_MS = 30 * 60 * 1000L;

    private final Map<Long, List<SseEmitter>> connections = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long interviewId, Supplier<InterviewStateResponse> state) {
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        emitter.onCompletion(() -> remove(interviewId, emitter));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> remove(interviewId, emitter));
        connections.compute(interviewId, (id, list) -> {
            List<SseEmitter> emitters = list == null ? new CopyOnWriteArrayList<>() : list;
            emitters.add(emitter);
            return emitters;
        });
        // 등록한 뒤에 읽어야 그 사이에 바뀐 상태를 놓치지 않는다.
        publish(interviewId, state);
        return emitter;
    }

    // 저장이 끝난(커밋된) 뒤에 부른다.
    public void publish(Long interviewId, Supplier<InterviewStateResponse> state) {
        List<SseEmitter> emitters = connections.get(interviewId);
        if (emitters == null) {
            return;
        }
        // 상태를 읽고 보내는 일을 묶어서, 예전 상태가 새 상태보다 늦게 도착하지 않게 한다.
        synchronized (emitters) {
            InterviewStateResponse current = state.get();
            for (SseEmitter emitter : emitters) {
                send(interviewId, emitter, SseEmitter.event().name("state").data(current, MediaType.APPLICATION_JSON));
                if (current.ended()) {
                    emitter.complete();
                }
            }
        }
    }

    // 답변하는 동안 보낼 내용이 없어도 중간 서버가 연결을 끊지 않게 한다.
    @Scheduled(fixedRate = 20_000)
    void keepAlive() {
        connections.forEach((interviewId, emitters) -> {
            synchronized (emitters) {
                emitters.forEach(emitter -> send(interviewId, emitter, SseEmitter.event().comment("keep-alive")));
            }
        });
    }

    private void send(Long interviewId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException exception) {
            // 사용자가 화면을 닫은 연결
            remove(interviewId, emitter);
        }
    }

    private void remove(Long interviewId, SseEmitter emitter) {
        connections.computeIfPresent(interviewId, (id, emitters) -> {
            emitters.remove(emitter);
            return emitters.isEmpty() ? null : emitters;
        });
    }
}
