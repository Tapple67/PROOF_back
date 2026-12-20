package com.proof.user.config;

import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 인증 메일 전용 스레드 풀 — 자료 분석 풀(analysisExecutor)과 나눠서,
 * 오래 걸리는 분석 뒤에 메일이 줄 서지 않게 한다.
 * <p>@EnableAsync는 global.config.AsyncConfig에 있다.
 */
@Configuration
public class MailAsyncConfig {

	public static final String MAIL_EXECUTOR = "mailExecutor";

	// 동시에 4건을 보내고 100건까지 기다리게 한다.
	@Bean(MAIL_EXECUTOR)
	ThreadPoolTaskExecutor mailExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(4);
		executor.setMaxPoolSize(4);
		executor.setQueueCapacity(100);
		executor.setThreadNamePrefix("mail-");

		// 큐가 가득 차면 버리지 않고 요청한 스레드가 직접 보낸다 (그 요청만 예전처럼 기다림).
		executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());

		// 서버를 끌 때 남은 메일을 최대 30초까지 보내고 끈다.
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(30);
		return executor;
	}
}
