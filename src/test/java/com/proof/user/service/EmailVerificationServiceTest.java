package com.proof.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.user.repository.UserRepository;

/** 가입 이메일 인증번호 (DB · 메일 없이) */
class EmailVerificationServiceTest {

	private static final String EMAIL = "new@example.com";

	/** 보낸 번호를 기억하는 가짜 메일 */
	static class FakeMail extends VerificationMailSender {
		String lastCode;
		FakeMail() { super(null, "", ""); }
		@Override public CompletableFuture<Void> send(String email, String code) {
			lastCode = code;
			return CompletableFuture.completedFuture(null);
		}
	}

	/** 테스트에서 시간을 앞으로 돌리는 시계 */
	static class MovableClock extends Clock {
		Instant now = Instant.parse("2026-12-17T00:00:00Z");
		void plus(Duration d) { now = now.plus(d); }
		@Override public ZoneId getZone() { return ZoneOffset.UTC; }
		@Override public Clock withZone(ZoneId zone) { return this; }
		@Override public Instant instant() { return now; }
	}

	FakeMail mail;
	MovableClock clock;
	UserRepository users;
	EmailVerificationService service;

	@BeforeEach
	void setUp() {
		mail = new FakeMail();
		clock = new MovableClock();
		users = mock(UserRepository.class);
		service = new EmailVerificationService(mail, users, clock);
	}

	private static ErrorCode codeOf(Throwable e) {
		return ((ProofException) e).getErrorCode();
	}

	@Test
	@DisplayName("보낸 6자리를 맞게 넣으면 인증되고, 가입에 한 번 쓰면 다시 인증해야 한다")
	void verifyThenConsume() {
		service.sendCode(" New@Example.com ");
		assertThat(mail.lastCode).matches("\\d{6}");

		service.verify(EMAIL, mail.lastCode);
		assertThatCode(() -> service.requireVerified("NEW@example.com")).doesNotThrowAnyException();

		service.consume(EMAIL);
		assertThatThrownBy(() -> service.requireVerified(EMAIL))
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED));
	}

	@Test
	@DisplayName("인증 안 한 이메일은 가입할 수 없다")
	void notVerified() {
		assertThatThrownBy(() -> service.requireVerified(EMAIL))
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED));
	}

	@Test
	@DisplayName("이미 가입된 이메일에는 번호를 보내지 않는다")
	void duplicated() {
		when(users.existsByEmail(EMAIL)).thenReturn(true);
		assertThatThrownBy(() -> service.sendCode(EMAIL))
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.EMAIL_DUPLICATED));
		assertThat(mail.lastCode).isNull();
	}

	@Test
	@DisplayName("1분 안에 다시 보내면 429, 1분 지나면 새 번호")
	void resendInterval() {
		service.sendCode(EMAIL);
		String first = mail.lastCode;
		clock.plus(Duration.ofSeconds(30));
		assertThatThrownBy(() -> service.sendCode(EMAIL))
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VERIFICATION_TOO_MANY_REQUESTS));

		clock.plus(Duration.ofSeconds(31));
		service.sendCode(EMAIL);
		assertThat(mail.lastCode).isNotNull();
		// 새 번호를 보냈으면 그 번호로 인증된다
		service.verify(EMAIL, mail.lastCode);
		assertThat(first).matches("\\d{6}");
	}

	@Test
	@DisplayName("10분이 지난 번호는 맞아도 실패")
	void expired() {
		service.sendCode(EMAIL);
		clock.plus(Duration.ofMinutes(10));
		assertThatThrownBy(() -> service.verify(EMAIL, mail.lastCode))
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
	}

	@Test
	@DisplayName("5번 틀리면 그 번호는 버려져서, 맞는 번호도 통하지 않는다")
	void tooManyWrong() {
		service.sendCode(EMAIL);
		String wrong = mail.lastCode.equals("000000") ? "111111" : "000000";
		for (int i = 0; i < EmailVerificationService.MAX_ATTEMPTS; i++) {
			assertThatThrownBy(() -> service.verify(EMAIL, wrong))
					.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
		}
		assertThatThrownBy(() -> service.verify(EMAIL, mail.lastCode))
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
	}

	@Test
	@DisplayName("인증은 30분 동안만 유효")
	void verifiedExpires() {
		service.sendCode(EMAIL);
		service.verify(EMAIL, mail.lastCode);
		clock.plus(Duration.ofMinutes(30));
		assertThatThrownBy(() -> service.requireVerified(EMAIL))
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED));
	}

	@Test
	@DisplayName("메일을 못 보내도 요청은 바로 끝나고, 번호가 취소돼서 1분을 기다리지 않고 다시 요청할 수 있다")
	void mailFails() {
		VerificationMailSender broken = mock(VerificationMailSender.class);
		when(broken.send(anyString(), anyString()))
				.thenReturn(CompletableFuture.failedFuture(new MailSendException("down")));
		EmailVerificationService failing = new EmailVerificationService(broken, users, clock);

		assertThatCode(() -> failing.sendCode(EMAIL)).doesNotThrowAnyException();
		assertThatCode(() -> failing.sendCode(EMAIL)).doesNotThrowAnyException(); // 429가 아니라 다시 시도됨
		verify(broken, times(2)).send(anyString(), anyString());
	}

	@Test
	@DisplayName("메일이 나중에 실패하면 그때 번호가 취소된다 (응답은 먼저 나감)")
	void mailFailsLater() {
		CompletableFuture<Void> result = new CompletableFuture<>();
		VerificationMailSender slow = mock(VerificationMailSender.class);
		when(slow.send(anyString(), anyString())).thenReturn(result);
		EmailVerificationService service = new EmailVerificationService(slow, users, clock);

		service.sendCode(EMAIL); // 메일 결과를 기다리지 않고 끝난다
		assertThatThrownBy(() -> service.sendCode(EMAIL)) // 아직 보내는 중이라 번호가 살아 있음
				.satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VERIFICATION_TOO_MANY_REQUESTS));

		result.completeExceptionally(new MailSendException("down"));
		assertThatCode(() -> service.sendCode(EMAIL)).doesNotThrowAnyException();
	}
}
