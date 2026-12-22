package com.proof.global.store;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * Redis에 두는 {@link TempStore} — 서버를 다시 켜도 남고, 서버가 여러 대여도 같은 값을 본다.
 * <p>유효 시간은 Redis가 지키고 지난 값은 Redis가 지운다. 모든 키 앞에 {@code proof:}를 붙인다.
 * <p>두 단계가 필요한 동작(올리고 처음이면 유효 시간 걸기, 같을 때만 지우기)은 Lua 스크립트로 한 번에 처리한다.
 */
public class RedisTempStore implements TempStore {

	private static final String PREFIX = "proof:";

	private static final RedisScript<Long> INCREMENT = new DefaultRedisScript<>("""
			local n = redis.call('INCR', KEYS[1])
			if n == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
			return n""", Long.class);

	private static final RedisScript<Long> DELETE_IF_EQUALS = new DefaultRedisScript<>("""
			if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end
			return 0""", Long.class);

	private final StringRedisTemplate redis;

	public RedisTempStore(StringRedisTemplate redis) {
		this.redis = redis;
	}

	@Override
	public void set(String key, String value, Duration ttl) {
		redis.opsForValue().set(PREFIX + key, value, ttl);
	}

	@Override
	public boolean setIfAbsent(String key, String value, Duration ttl) {
		return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(PREFIX + key, value, ttl));
	}

	@Override
	public Optional<String> get(String key) {
		return Optional.ofNullable(redis.opsForValue().get(PREFIX + key));
	}

	@Override
	public Optional<String> getAndDelete(String key) {
		return Optional.ofNullable(redis.opsForValue().getAndDelete(PREFIX + key));
	}

	@Override
	public void delete(String key) {
		redis.delete(PREFIX + key);
	}

	@Override
	public boolean deleteIfEquals(String key, String expected) {
		Long deleted = redis.execute(DELETE_IF_EQUALS, List.of(PREFIX + key), expected);
		return deleted != null && deleted > 0;
	}

	@Override
	public long increment(String key, Duration ttl) {
		Long count = redis.execute(INCREMENT, List.of(PREFIX + key), String.valueOf(ttl.toMillis()));
		return count == null ? 0 : count;
	}
}
