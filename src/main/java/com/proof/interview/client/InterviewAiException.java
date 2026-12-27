package com.proof.interview.client;

/** Python AI 서버가 면접 요청을 처리하지 못함. 메시지는 지원자에게 보여 줄 수 있는 말이다. */
public class InterviewAiException extends RuntimeException {

    public InterviewAiException(String message, Throwable cause) {
        super(message, cause);
    }
}
