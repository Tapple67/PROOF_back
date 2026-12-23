package com.proof.user.activity;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import com.proof.global.store.MemoryTempStore;
import com.proof.global.store.TempStore;

import lombok.extern.slf4j.Slf4j;

/**
 * 행동 로그를 다른 스레드에서 저장한다. 저장이 실패해도 로그만 남기고 넘어간다 (요청에는 영향 없음).
 * <p>접속(VISIT)은 화면마다 여러 번 불려서, 회원당 하루(한국 시간) 1번만 남긴다.
 * 오늘 남겼다는 표시는 {@link TempStore}에 {@code visit:{회원}:{날짜}}로 2일 동안 둔다 (재시작해도 중복 없음).
 */
@Slf4j
@Component
public class ActivityLogWriter {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	private static final Duration VISIT_MARK_VALIDITY = Duration.ofDays(2);

	private final UserActivityLogRepository repository;
	private final Clock clock;
	private final TempStore store;

	@Autowired
	public ActivityLogWriter(UserActivityLogRepository repository, TempStore store) {
		this(repository, Clock.system(SEOUL), store);
	}

	/** 테스트에서 날짜를 움직이려고 Clock을 받는다 (메모리 저장소) */
	ActivityLogWriter(UserActivityLogRepository repository, Clock clock) {
		this(repository, clock, new MemoryTempStore(clock));
	}

	private ActivityLogWriter(UserActivityLogRepository repository, Clock clock, TempStore store) {
		this.repository = repository;
		this.clock = clock;
		this.store = store;
	}

	@Async(ActivityLogConfig.ACTIVITY_EXECUTOR)
	public void write(Long userId, ActivityType action, Long targetId) {
		String visitMark = null;
		if (action == ActivityType.VISIT) {
			visitMark = "visit:" + userId + ":" + LocalDate.now(clock);
			// 오늘 표시를 "없을 때만" 넣는다 — 이미 있으면 오늘 남긴 것
			if (!store.setIfAbsent(visitMark, "1", VISIT_MARK_VALIDITY)) {
				return;
			}
		}
		try {
			repository.save(UserActivityLog.of(userId, action, targetId));
		} catch (RuntimeException e) {
			if (visitMark != null) {
				store.delete(visitMark); // 못 남겼으면 다음 접속 때 다시 남기도록
			}
			log.warn("행동 로그를 저장하지 못했습니다: 회원 {} · {}", userId, action, e);
		}
	}
}
