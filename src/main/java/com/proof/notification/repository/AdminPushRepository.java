package com.proof.notification.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.notification.entity.PushToken;
import com.proof.notification.repository.DeadlineNotifyRepository.UserToken;

// table: push_tokens · users
public interface AdminPushRepository extends JpaRepository<PushToken, Long> {

	/** 기기를 등록한 모든 회원의 토큰 */
	@Query("select t.user.id as userId, t.token as token from PushToken t")
	List<UserToken> findAllTokens();

	/** 이메일로 회원 번호 찾기 */
	@Query("select u.id as id, u.email as email from User u where u.email in :emails")
	List<UserEmail> findUsersByEmail(@Param("emails") Collection<String> emails);

	/** 기기를 등록한 회원 수 (화면 안내용) */
	@Query("select count(distinct t.user.id) from PushToken t")
	long countUsersWithToken();

	interface UserEmail {
		Long getId();

		String getEmail();
	}
}
