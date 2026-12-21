package com.proof.user.activity;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import lombok.extern.slf4j.Slf4j;

/**
 * 행동 로그 저장 전용 스레드 풀 — 요청은 로그 저장을 기다리지 않는다.
 * <p>@EnableAsync는 global.config.AsyncConfig에 있다.
 */
@Slf4j
@Configuration
public class ActivityLogConfig {

	public static final String ACTIVITY_EXECUTOR = "activityExecutor";

	// 로그는 한 건이 가벼워서 2개로 충분하다. 1000건까지 기다리고, 넘치면 요청을 막지 않고 그 로그만 버린다.
	@Bean(ACTIVITY_EXECUTOR)
	ThreadPoolTaskExecutor activityExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(2);
		executor.setMaxPoolSize(2);
		executor.setQueueCapacity(1000);
		executor.setThreadNamePrefix("activity-");
		executor.setRejectedExecutionHandler((task, pool) -> log.warn("행동 로그 대기 줄이 가득 차서 한 건을 버렸습니다"));
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(10);
		return executor;
	}
}
