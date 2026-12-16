package com.proof.global.config;

import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 자료 임베딩 · 공고 분석처럼 오래 걸리는 작업을 요청과 분리해서 실행한다.
 * <p>사용할 메서드에 @Async(AsyncConfig.ANALYSIS_EXECUTOR)를 붙인다.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String ANALYSIS_EXECUTOR = "analysisExecutor";

    // 동시에 2건을 처리하고 50건까지 기다리게 한다.
    @Bean(ANALYSIS_EXECUTOR)
    ThreadPoolTaskExecutor analysisExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("analysis-");

        // 대기 큐가 가득 차면 작업을 버리지 않고 요청한 스레드가 직접 처리한다.
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

        // 서버를 정상 종료할 때 남은 작업을 최대 30초까지 기다린다.
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }
}
