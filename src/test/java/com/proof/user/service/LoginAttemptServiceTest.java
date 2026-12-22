package com.proof.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.store.MemoryTempStore;

/** 로그인 시도 제한 (DB 없이) */
class LoginAttemptServiceTest {

	LoginAttemptService attempts = new LoginAttemptService(new MemoryTempStore(Clock.systemUTC()));

	@Test
	@DisplayName("15분 안에 5번까지만 시도할 수 있고, 성공하면 다시 처음부터 센다")
	void lockAfterFive() {
		for (int i = 0; i < LoginAttemptService.MAX_ATTEMPTS; i++) {
			assertThatCode(() -> attempts.check("A@b.com")).doesNotThrowAnyException();
		}
		assertThatThrownBy(() -> attempts.check(" a@B.com "))
				.satisfies(e -> assertThat(((ProofException) e).getErrorCode()).isEqualTo(ErrorCode.LOGIN_LOCKED));

		attempts.reset("a@b.com");
		assertThatCode(() -> attempts.check("a@b.com")).doesNotThrowAnyException();
	}
}
