package com.proof.global.store;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 서버 메모리에 두는 {@link TempStore} — Redis 없이 개발 · 테스트할 때 쓴다.
 * <p>서버를 다시 켜면 모두 사라지고, 서버가 여러 대면 공유되지 않는다.
 * <p>한 키에 대한 확인 → 변경은 {@code compute}로 한 동작에 처리한다 (Redis 명령 하나와 같은 효과).
 * 유효 시간이 지난 값은 읽을 때 없는 것으로 보고, 1분에 한 번 쓸 때 몰아서 지운다.
 */
public class MemoryTempStore implements TempStore {

	private static final Duration CLEANUP_INTERVAL = Duration.ofMinutes(1);

	private final Map<String, Entry> entries = new ConcurrentHashMap<>();
	private final Clock clock;
	private volatile Instant nextCleanup;

	public MemoryTempStore(Clock clock) {
		this.clock = clock;
		this.nextCleanup = clock.instant().plus(CLEANUP_INTERVAL);
	}

	@Override
	public void set(String key, String value, Duration ttl) {
		Instant now = now();
		entries.put(key, new Entry(value, now.plus(ttl)));
	}

	@Override
	public boolean setIfAbsent(String key, String value, Duration ttl) {
		Instant now = now();
		AtomicBoolean created = new AtomicBoolean();
		entries.compute(key, (k, old) -> {
			if (old != null && old.aliveAt(now)) {
				return old;
			}
			created.set(true);
			return new Entry(value, now.plus(ttl));
		});
		return created.get();
	}

	@Override
	public Optional<String> get(String key) {
		Entry entry = entries.get(key);
		return entry != null && entry.aliveAt(clock.instant()) ? Optional.of(entry.value()) : Optional.empty();
	}

	@Override
	public Optional<String> getAndDelete(String key) {
		Entry entry = entries.remove(key);
		return entry != null && entry.aliveAt(clock.instant()) ? Optional.of(entry.value()) : Optional.empty();
	}

	@Override
	public void delete(String key) {
		entries.remove(key);
	}

	@Override
	public boolean deleteIfEquals(String key, String expected) {
		Instant now = clock.instant();
		AtomicBoolean deleted = new AtomicBoolean();
		entries.computeIfPresent(key, (k, old) -> {
			if (old.aliveAt(now) && old.value().equals(expected)) {
				deleted.set(true);
				return null;
			}
			return old;
		});
		return deleted.get();
	}

	@Override
	public long increment(String key, Duration ttl) {
		Instant now = now();
		AtomicLong result = new AtomicLong();
		entries.compute(key, (k, old) -> {
			Entry next = old != null && old.aliveAt(now)
					? new Entry(String.valueOf(Long.parseLong(old.value()) + 1), old.expiresAt())
					: new Entry("1", now.plus(ttl));
			result.set(Long.parseLong(next.value()));
			return next;
		});
		return result.get();
	}

	/** 지금 시각 — 쓸 때마다 부르고, 1분이 지났으면 만료된 값을 몰아서 지운다 */
	private Instant now() {
		Instant now = clock.instant();
		if (!now.isBefore(nextCleanup)) {
			nextCleanup = now.plus(CLEANUP_INTERVAL);
			entries.values().removeIf(entry -> !entry.aliveAt(now));
		}
		return now;
	}

	private record Entry(String value, Instant expiresAt) {
		boolean aliveAt(Instant now) {
			return now.isBefore(expiresAt);
		}
	}
}
