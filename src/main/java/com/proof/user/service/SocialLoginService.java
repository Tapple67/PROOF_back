package com.proof.user.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.user.dto.SocialProfile;
import com.proof.user.entity.SocialAccount;
import com.proof.user.entity.User;
import com.proof.user.repository.SocialAccountRepository;
import com.proof.user.repository.UserRepository;

/**
 * 소셜 로그인 — 연결된 회원을 찾고, 처음이면 개인 회원으로 가입시킨다
 */
@Service
@RequiredArgsConstructor
public class SocialLoginService {

	/** users.name 길이 */
	private static final int NAME_MAX = 50;

	private final SocialAccountRepository socialAccountRepository;
	private final UserRepository userRepository;

	/** @return 로그인할 회원 ID */
	@Transactional
	public Long findOrSignUp(SocialProfile profile) {
		// 1. 이미 연결된 소셜 계정이면 그 회원, 아니면 새로 가입
		return socialAccountRepository
				.findByProviderAndProviderUserId(profile.provider(), profile.providerUserId())
				.map(account -> account.getUser().getId())
				.orElseGet(() -> signUp(profile));
	}

	private Long signUp(SocialProfile profile) {
		// 2. 확인된 이메일이 없으면 가입할 수 없다
		if (!StringUtils.hasText(profile.email())) {
			throw new ProofException(ErrorCode.SOCIAL_EMAIL_REQUIRED);
		}
		String email = profile.email().trim().toLowerCase();

		// 3. 같은 이메일의 회원이 있으면 자동으로 합치지 않고 막는다
		//    (일반 가입은 이메일 인증을 하지 않아, 그 계정의 주인이 같은 사람인지 알 수 없다)
		if (userRepository.existsByEmail(email)) {
			throw new ProofException(ErrorCode.EMAIL_DUPLICATED);
		}

		// 4. 회원과 소셜 연결을 함께 저장
		User user = userRepository.save(User.createSocial(email, nameOf(profile, email)));
		socialAccountRepository.save(SocialAccount.create(user, profile.provider(), profile.providerUserId()));
		return user.getId();
	}

	/** 이름이 없으면 이메일 앞부분, 너무 길면 50자까지 */
	private static String nameOf(SocialProfile profile, String email) {
		String name = StringUtils.hasText(profile.name())
				? profile.name().trim() : email.substring(0, email.indexOf('@'));
		return name.length() > NAME_MAX ? name.substring(0, NAME_MAX) : name;
	}
}
