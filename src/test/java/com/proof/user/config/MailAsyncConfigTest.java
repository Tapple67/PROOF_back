package com.proof.user.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

class MailAsyncConfigTest {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withUserConfiguration(MailAsyncConfig.class);

	@Test
	void 설정이_없으면_메일_스레드는_16개다() {
		runner.run(context -> {
			ThreadPoolTaskExecutor executor = context.getBean(MailAsyncConfig.MAIL_EXECUTOR, ThreadPoolTaskExecutor.class);
			assertThat(executor.getCorePoolSize()).isEqualTo(16);
			assertThat(executor.getMaxPoolSize()).isEqualTo(16);
			assertThat(executor.getQueueCapacity()).isEqualTo(100);
		});
	}

	@Test
	void mail_pool_size로_스레드_수를_바꾼다() {
		runner.withPropertyValues("mail.pool-size=32").run(context -> {
			ThreadPoolTaskExecutor executor = context.getBean(MailAsyncConfig.MAIL_EXECUTOR, ThreadPoolTaskExecutor.class);
			assertThat(executor.getCorePoolSize()).isEqualTo(32);
			assertThat(executor.getMaxPoolSize()).isEqualTo(32);
		});
	}
}
