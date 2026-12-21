package com.proof.user.activity.churn;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.proof.user.activity.churn.dto.ChurnRunResult;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 이탈 채점 배치 — 서비스만 부른다
 * <p>실서버는 매일 14:30~18:30에만 켜져 있어서 기본 실행 시각을 15:10(한국 시간, 마감 알림 15:00 다음)으로 둔다.
 * churn.run-on-startup=true면 서버가 켜질 때도 한 번 돈다. 같은 날 다시 돌아도 점수만 덮어쓰고 푸시는 7일에 한 번만 간다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChurnScoreJob {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private final ChurnScoringService service;

	@Value("${churn.run-on-startup:false}")
	private boolean runOnStartup;

	@Scheduled(cron = "${churn.cron:0 10 15 * * *}", zone = "Asia/Seoul")
	public void daily() {
		run("정해진 시각");
	}

	@EventListener(ApplicationReadyEvent.class)
	public void onStartup() {
		if (runOnStartup) {
			run("서버 시작");
		}
	}

	/**
	 * 지금 한 번 실행 — 오늘(한국 날짜) 기준.
	 * <p>pushed_at은 JVM 시간대의 현재 시각으로 넘긴다 (Hibernate가 한국 시간으로 바꿔 저장).
	 */
	public ChurnRunResult runNow() {
		return service.run(LocalDate.now(SEOUL), LocalDateTime.now());
	}

	private void run(String why) {
		try {
			runNow();
		} catch (Exception e) {
			// 실패해도 서버는 계속 — 다음 실행에 다시 시도한다
			log.error("[이탈 채점] 실행 실패 ({})", why, e);
		}
	}
}
