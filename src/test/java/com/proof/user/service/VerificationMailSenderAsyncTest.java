package com.proof.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.proof.user.config.MailAsyncConfig;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/** 인증 메일이 요청 스레드가 아니라 메일 전용 스레드(mail-)에서 나가는지 — Spring 프록시를 거쳐 확인 */
@SpringJUnitConfig(VerificationMailSenderAsyncTest.Config.class)
class VerificationMailSenderAsyncTest {

	static final long SMTP_MILLIS = 2_000;
	static final AtomicReference<String> sentOn = new AtomicReference<>();

	@TestConfiguration
	@EnableAsync
	@Import(MailAsyncConfig.class)
	static class Config {

		/** 보내는 데 2초 걸리는 가짜 메일 서버 — 보낸 스레드 이름을 기억한다 */
		@Bean
		JavaMailSender javaMailSender() throws Exception {
			JavaMailSender javaMail = mock(JavaMailSender.class);
			when(javaMail.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
			doAnswer(invocation -> {
				Thread.sleep(SMTP_MILLIS);
				sentOn.set(Thread.currentThread().getName());
				return null;
			}).when(javaMail).send(any(MimeMessage.class));
			return javaMail;
		}

		@Bean
		VerificationMailSender verificationMailSender(ObjectProvider<JavaMailSender> javaMailSender) {
			return new VerificationMailSender(javaMailSender, "smtp.test", "proof@test");
		}
	}

	@Autowired
	VerificationMailSender mailSender;

	@Test
	@DisplayName("부른 쪽은 SMTP를 기다리지 않고, 메일은 mail- 스레드에서 나간다")
	void sendsOnMailThread() throws Exception {
		long start = System.nanoTime();
		CompletableFuture<Void> result = mailSender.send("new@example.com", "123456");
		long tookMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

		assertThat(tookMillis).isLessThan(SMTP_MILLIS / 4); // 2초짜리 전송을 기다리지 않았다
		assertThat(result).isNotDone();

		result.get(5, TimeUnit.SECONDS); // 전송이 끝날 때까지 기다린 뒤 확인
		assertThat(sentOn.get()).startsWith("mail-").isNotEqualTo(Thread.currentThread().getName());
	}
}
