package com.proof.interview.config;

import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** 면접 전용 작업 스레드 — 공고 분석이 밀려 있어도 면접 채점이 그 뒤에서 기다리지 않게 나눈다. */
@Configuration
public class InterviewAsyncConfig {

    public static final String INTERVIEW_EXECUTOR = "interviewExecutor";

    @Bean(INTERVIEW_EXECUTOR)
    ThreadPoolTaskExecutor interviewExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(3);
        executor.setMaxPoolSize(3);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("interview-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }
}
