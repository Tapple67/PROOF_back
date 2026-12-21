package com.proof.user.config;

import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.beans.factory.annotation.Value;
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

	/**
	 * 동시에 poolSize건(기본 16)을 보내고 100건까지 기다리게 한다.
	 * <p>필요한 크기 ≈ 초당 인증 요청 수 × 메일 1통 보내는 시간(약 1.5초).
	 * 부하 실험(12-21): 100명 동시 요청 때 마지막 메일 도착이 4개면 38초, 16개면 11초.
	 * 메일 서버(Gmail)의 동시 연결 한도를 넘지 않게 너무 크게 잡지 않는다.
	 * 서버에서는 환경 변수 MAIL_POOL_SIZE로 바꿀 수 있다.
	 */
	@Bean(MAIL_EXECUTOR)
	ThreadPoolTaskExecutor mailExecutor(@Value("${mail.pool-size:16}") int poolSize) {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(poolSize);
		executor.setMaxPoolSize(poolSize);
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
