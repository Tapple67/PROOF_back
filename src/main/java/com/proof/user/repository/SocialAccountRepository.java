package com.proof.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.user.entity.SocialAccount;
import com.proof.user.entity.SocialProvider;

// table: social_accounts
public interface SocialAccountRepository extends JpaRepository<SocialAccount, Long> {

	/** 소셜 로그인 — 연결된 회원까지 한 번에 조회 */
	@EntityGraph(attributePaths = "user")
	Optional<SocialAccount> findByProviderAndProviderUserId(SocialProvider provider, String providerUserId);
}
