package com.proof.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 마감 알림 배치 — 서비스만 부른다
 * <p>실서버는 매일 14:30~18:30에만 켜져 있어서 기본 실행 시각을 15:00(한국 시간)으로 둔다.
 * push.deadline.run-on-startup=true면 서버가 켜질 때도 한 번 돈다 (실서버 compose에서 켬). 이미 보낸 건 다시 보내지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadlineNotifyJob {

	private final DeadlineNotifyService deadlineNotifyService;

	@Value("${push.deadline.run-on-startup:false}")
	private boolean runOnStartup;

	@Scheduled(cron = "${push.deadline.cron:0 0 15 * * *}", zone = "Asia/Seoul")
	public void daily() {
		run("정해진 시각");
	}

	@EventListener(ApplicationReadyEvent.class)
	public void onStartup() {
		if (runOnStartup) {
			run("서버 시작");
		}
	}

	private void run(String why) {
		try {
			deadlineNotifyService.notifyDeadlines();
		} catch (Exception e) {
			// 실패해도 서버는 계속 — 다음 실행에 다시 시도한다
			log.error("[마감 알림] 실행 실패 ({})", why, e);
		}
	}
}
