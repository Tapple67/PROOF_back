package com.proof.user.activity;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 행동 로그를 다른 스레드에서 저장한다. 저장이 실패해도 로그만 남기고 넘어간다 (요청에는 영향 없음).
 * <p>접속(VISIT)은 화면마다 여러 번 불려서, 회원당 하루(한국 시간) 1번만 남긴다.
 */
@Slf4j
@Component
public class ActivityLogWriter {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private final UserActivityLogRepository repository;
	private final Clock clock;

	/** 회원 → 마지막으로 접속을 남긴 날 */
	private final Map<Long, LocalDate> lastVisit = new ConcurrentHashMap<>();

	@Autowired
	public ActivityLogWriter(UserActivityLogRepository repository) {
		this(repository, Clock.system(SEOUL));
	}

	/** 테스트에서 날짜를 움직이려고 Clock을 받는다 */
	ActivityLogWriter(UserActivityLogRepository repository, Clock clock) {
		this.repository = repository;
		this.clock = clock;
	}

	@Async(ActivityLogConfig.ACTIVITY_EXECUTOR)
	public void write(Long userId, ActivityType action, Long targetId) {
		if (action == ActivityType.VISIT && alreadyVisitedToday(userId)) {
			return;
		}
		try {
			repository.save(UserActivityLog.of(userId, action, targetId));
		} catch (RuntimeException e) {
			log.warn("행동 로그를 저장하지 못했습니다: 회원 {} · {}", userId, action, e);
		}
	}

	private boolean alreadyVisitedToday(Long userId) {
		LocalDate today = LocalDate.now(clock);
		LocalDate before = lastVisit.put(userId, today);
		if (lastVisit.size() > 100_000) {
			lastVisit.values().removeIf(day -> day.isBefore(today)); // 어제 이전 기록은 필요 없다
		}
		return today.equals(before);
	}
}
