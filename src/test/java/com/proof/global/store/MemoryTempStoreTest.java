package com.proof.global.store;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 메모리 저장소 — Redis 명령과 같은 결과를 내는지 (유효 시간 · 동시 요청) */
class MemoryTempStoreTest {

	static class MovableClock extends Clock {
		Instant now = Instant.parse("2026-12-22T00:00:00Z");
		@Override public ZoneId getZone() { return ZoneOffset.UTC; }
		@Override public Clock withZone(ZoneId zone) { return this; }
		@Override public Instant instant() { return now; }
	}

	MovableClock clock = new MovableClock();
	MemoryTempStore store = new MemoryTempStore(clock);

	@Test
	@DisplayName("유효 시간이 지나면 없는 것으로 본다")
	void expires() {
		store.set("a", "1", Duration.ofSeconds(10));
		clock.now = clock.now.plusSeconds(9);
		assertThat(store.get("a")).contains("1");
		clock.now = clock.now.plusSeconds(1);
		assertThat(store.get("a")).isEmpty();
		assertThat(store.setIfAbsent("a", "2", Duration.ofSeconds(10))).isTrue();
	}

	@Test
	@DisplayName("꺼내면서 지우기는 한 번만 값을 준다 · 같을 때만 지우기")
	void getAndDeleteOnce() {
		store.set("t", "7", Duration.ofMinutes(1));
		assertThat(store.getAndDelete("t")).contains("7");
		assertThat(store.getAndDelete("t")).isEmpty();

		store.set("c", "new", Duration.ofMinutes(1));
		assertThat(store.deleteIfEquals("c", "old")).isFalse();
		assertThat(store.deleteIfEquals("c", "new")).isTrue();
	}

	@Test
	@DisplayName("숫자 올리기는 처음 올린 때부터 유효 시간이 간다")
	void incrementWindow() {
		assertThat(store.increment("n", Duration.ofMinutes(15))).isEqualTo(1);
		clock.now = clock.now.plus(Duration.ofMinutes(10));
		assertThat(store.increment("n", Duration.ofMinutes(15))).isEqualTo(2);
		clock.now = clock.now.plus(Duration.ofMinutes(5));
		assertThat(store.increment("n", Duration.ofMinutes(15))).isEqualTo(1);
	}

	@Test
	@DisplayName("동시에 200번 올려도 200, 동시에 없을 때만 넣기는 1번만 성공")
	void concurrent() throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(16);
		try {
			List<Callable<Boolean>> tasks = new ArrayList<>();
			for (int i = 0; i < 200; i++) {
				tasks.add(() -> {
					store.increment("count", Duration.ofMinutes(1));
					return store.setIfAbsent("once", "1", Duration.ofMinutes(1));
				});
			}
			long created = 0;
			for (Future<Boolean> f : pool.invokeAll(tasks)) {
				created += f.get() ? 1 : 0;
			}
			assertThat(store.get("count")).contains("200");
			assertThat(created).isEqualTo(1);
		} finally {
			pool.shutdownNow();
		}
	}
}
