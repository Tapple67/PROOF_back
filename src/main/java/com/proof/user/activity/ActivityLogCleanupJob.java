package com.proof.user.activity;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 오래된 행동 로그 지우기 — 매일 15:20(한국 시간)에 보관 기간(기본 90일)이 지난 로그를 지운다.
 * <p>실서버가 14:30~18:30에만 켜져 있어 새벽에는 돌지 않으므로 낮 시간(이탈 채점 15:10 다음)에 둔다.
 * <p>이탈 특징은 최근 28일만 쓰므로 90일이면 충분하다. 탈퇴 회원 로그도 똑같이 지운다.
 * @EnableScheduling은 notification.config.NotificationConfig에 있다.
 */
@Slf4j
@Component
public class ActivityLogCleanupJob {

	private final UserActivityLogRepository repository;
	private final int retentionDays;
	private final Clock clock;

	@Autowired
	public ActivityLogCleanupJob(UserActivityLogRepository repository,
			@Value("${activity.log.retention-days:90}") int retentionDays) {
		this(repository, retentionDays, Clock.system(ZoneId.of("Asia/Seoul")));
	}

	ActivityLogCleanupJob(UserActivityLogRepository repository, int retentionDays, Clock clock) {
		this.repository = repository;
		this.retentionDays = retentionDays;
		this.clock = clock;
	}

	@Scheduled(cron = "${activity.log.cleanup-cron:0 20 15 * * *}", zone = "Asia/Seoul")
	public int run() {
		LocalDateTime before = LocalDateTime.now(clock).minusDays(retentionDays);
		int deleted = repository.deleteOlderThan(before);
		log.info("[행동 로그] {}일 지난 로그 {}건을 지웠습니다", retentionDays, deleted);
		return deleted;
	}
}
