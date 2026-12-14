package com.proof.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.dto.SocialProfile;
import com.proof.user.entity.User;
import com.proof.user.entity.UserRole;
import com.proof.user.repository.SocialAccountRepository;
import com.proof.user.repository.UserRepository;
import com.proof.user.service.SocialLoginService;

/** 소셜 로그인 — 회원 찾기 · 가입 */
class SocialLoginServiceTest extends IntegrationTestSupport {

	@Autowired
	SocialLoginService socialLoginService;

	@Autowired
	UserRepository userRepository;

	@Autowired
	SocialAccountRepository socialAccountRepository;

	@Test
	@DisplayName("처음이면 비밀번호 없는 개인 회원으로 가입하고, 다음부터는 같은 회원을 찾는다")
	void signUpThenFind() {
		Long id = socialLoginService.findOrSignUp(google("g-1", "New.One@Example.com", true, "홍길동"));

		User user = userRepository.findById(id).orElseThrow();
		assertThat(user.getEmail()).isEqualTo("new.one@example.com");
		assertThat(user.getPasswordHash()).isNull();
		assertThat(user.getRole()).isEqualTo(UserRole.PERSONAL);

		// 구글 쪽 이메일 · 이름이 바뀌어도 고유 번호가 같으면 같은 회원
		assertThat(socialLoginService.findOrSignUp(google("g-1", "changed@example.com", true, "다른이름"))).isEqualTo(id);
		assertThat(socialAccountRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("같은 이메일의 회원이 있으면 합치지 않고 막는다 (대소문자 무시)")
	void duplicatedEmail() {
		long before = userRepository.count();

		assertFails(ErrorCode.EMAIL_DUPLICATED,
				() -> socialLoginService.findOrSignUp(google("g-2", "ADMIN@proof.example.com", true, "홍길동")));
		assertThat(userRepository.count()).isEqualTo(before);
	}

	@Test
	@DisplayName("이메일이 없거나 확인되지 않았으면 가입할 수 없다")
	void emailRequired() {
		assertFails(ErrorCode.SOCIAL_EMAIL_REQUIRED,
				() -> socialLoginService.findOrSignUp(google("g-3", "a@example.com", false, "홍길동")));
		assertFails(ErrorCode.SOCIAL_EMAIL_REQUIRED,
				() -> socialLoginService.findOrSignUp(google("g-3", "a@example.com", null, "홍길동")));
		assertFails(ErrorCode.SOCIAL_EMAIL_REQUIRED,
				() -> socialLoginService.findOrSignUp(google("g-3", null, true, "홍길동")));
	}

	@Test
	@DisplayName("이름이 없으면 이메일 앞부분, 길면 50자까지")
	void name() {
		Long noName = socialLoginService.findOrSignUp(google("g-4", "noname@example.com", true, null));
		Long longName = socialLoginService.findOrSignUp(google("g-5", "long@example.com", true, "가".repeat(80)));

		assertThat(userRepository.findById(noName).orElseThrow().getName()).isEqualTo("noname");
		assertThat(userRepository.findById(longName).orElseThrow().getName()).hasSize(50);
	}

	private static SocialProfile google(String sub, String email, Boolean verified, String name) {
		Map<String, Object> attributes = new HashMap<>(); // Map.of는 null을 못 담는다
		attributes.put("sub", sub);
		attributes.put("email", email);
		attributes.put("email_verified", verified);
		attributes.put("name", name);
		return SocialProfile.fromGoogle(attributes);
	}

	private static void assertFails(ErrorCode code, ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOfSatisfying(ProofException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(code));
	}
}
