package com.proof.interview.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.proof.interview.config.InterviewAsyncConfig;
import com.proof.interview.repository.MockInterviewRepository;

import lombok.RequiredArgsConstructor;

/** 면접의 AI 작업을 요청과 분리해서 실행한다. */
@Component
@RequiredArgsConstructor
public class InterviewWorker {

    private static final Logger log = LoggerFactory.getLogger(InterviewWorker.class);

    private final InterviewProcessor processor;
    private final MockInterviewRepository interviews;

    @Async(InterviewAsyncConfig.INTERVIEW_EXECUTOR)
    public void advance(Long interviewId) {
        run(interviewId);
    }

    // 서버가 꺼지면서 멈춘 면접을 이어서 진행한다.
    @Async(InterviewAsyncConfig.INTERVIEW_EXECUTOR)
    @EventListener(ApplicationReadyEvent.class)
    public void resumeUnfinished() {
        interviews.findUnfinishedIds().forEach(this::run);
    }

    private void run(Long interviewId) {
        try {
            processor.advance(interviewId);
        } catch (RuntimeException exception) {
            log.error("면접 작업 실패: interviewId={}", interviewId, exception);
        }
    }
}
