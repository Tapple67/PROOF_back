package com.proof.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.JwtProvider;
import com.proof.global.security.RefreshTokenStore;
import com.proof.user.dto.SignUpRequest;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

/** 개인 가입 — 이메일 인증을 마쳐야만 저장된다 (DB 없이) */
class AuthServiceSignUpTest {

	UserRepository users;
	EmailVerificationService verification;
	AuthService service;

	@BeforeEach
	void setUp() {
		users = mock(UserRepository.class);
		verification = mock(EmailVerificationService.class);
		PasswordEncoder encoder = mock(PasswordEncoder.class);
		when(encoder.encode(any())).thenReturn("hash");
		when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
		service = new AuthService(users, encoder, mock(JwtProvider.class), mock(RefreshTokenStore.class), verification,
				mock(LoginAttemptService.class));
	}

	@Test
	@DisplayName("인증 안 한 이메일 → EMAIL_NOT_VERIFIED, 저장하지 않는다")
	void notVerified() {
		org.mockito.Mockito.doThrow(new ProofException(ErrorCode.EMAIL_NOT_VERIFIED))
				.when(verification).requireVerified("new@example.com");

		assertThatThrownBy(() -> service.signUp(new SignUpRequest("New@example.com", "proof1234!", "새회원")))
				.isInstanceOf(ProofException.class)
				.satisfies(e -> assertThat(((ProofException) e).getErrorCode()).isEqualTo(ErrorCode.EMAIL_NOT_VERIFIED));
		verify(users, never()).save(any());
	}

	@Test
	@DisplayName("인증한 이메일 → 가입하고 인증 상태를 지운다")
	void verified() {
		var response = service.signUp(new SignUpRequest("new@example.com", "proof1234!", "새회원"));

		assertThat(response.email()).isEqualTo("new@example.com");
		verify(verification).consume("new@example.com");
	}
}
