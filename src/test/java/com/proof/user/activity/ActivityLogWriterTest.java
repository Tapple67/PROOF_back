package com.proof.user.activity;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ActivityLogWriterTest {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private final UserActivityLogRepository repository = mock(UserActivityLogRepository.class);

	private static Clock at(String isoInstant) {
		return Clock.fixed(Instant.parse(isoInstant), SEOUL);
	}

	@Test
	@DisplayName("접속(VISIT)은 같은 회원 · 같은 날(한국 시간) 1번만 남기고, 다른 행동은 매번 남긴다")
	void visitOncePerDay() {
		ActivityLogWriter writer = new ActivityLogWriter(repository, at("2026-12-21T01:00:00Z")); // 한국 10시
		writer.write(1L, ActivityType.VISIT, null);
		writer.write(1L, ActivityType.VISIT, null);
		writer.write(2L, ActivityType.VISIT, null);
		writer.write(1L, ActivityType.POSTING_VIEW, 5L);
		writer.write(1L, ActivityType.POSTING_VIEW, 5L);
		verify(repository, times(4)).save(any());
	}

	@Test
	@DisplayName("한국 날짜가 바뀌면 다시 남긴다 (UTC 15시 = 한국 자정)")
	void nextDayInSeoul() {
		MovableClock clock = new MovableClock(Instant.parse("2026-12-21T14:59:00Z")); // 한국 23:59
		ActivityLogWriter writer = new ActivityLogWriter(repository, clock);
		writer.write(1L, ActivityType.VISIT, null);
		clock.now = Instant.parse("2026-12-21T15:00:00Z"); // 한국 다음 날 00:00
		writer.write(1L, ActivityType.VISIT, null);
		writer.write(1L, ActivityType.VISIT, null);
		verify(repository, times(2)).save(any());
	}

	@Test
	@DisplayName("저장이 실패해도 예외를 밖으로 던지지 않는다")
	void saveFails() {
		given(repository.save(any())).willThrow(new IllegalStateException("DB 끊김"));
		ActivityLogWriter writer = new ActivityLogWriter(repository, at("2026-12-21T01:00:00Z"));
		assertThatCode(() -> writer.write(1L, ActivityType.CHAT, null)).doesNotThrowAnyException();
	}

	/** 테스트에서 시각을 옮길 수 있는 시계 */
	private static final class MovableClock extends Clock {
		Instant now;

		MovableClock(Instant now) {
			this.now = now;
		}

		@Override
		public ZoneId getZone() {
			return SEOUL;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}
}
