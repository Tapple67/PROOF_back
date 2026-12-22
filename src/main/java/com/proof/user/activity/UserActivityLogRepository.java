package com.proof.user.activity;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserActivityLogRepository extends JpaRepository<UserActivityLog, Long> {

	/** 기준 시각보다 오래된 로그를 한 번에 지운다 — 지운 줄 수 */
	@Transactional
	@Modifying
	@Query("delete from UserActivityLog l where l.createdAt < :before")
	int deleteOlderThan(@Param("before") LocalDateTime before);
}
