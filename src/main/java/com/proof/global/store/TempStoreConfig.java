package com.proof.global.store;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * {@link TempStore}를 고른다 — {@code proof.store=redis}면 Redis, 아니면 서버 메모리 (기본).
 * <p>Redis 주소는 {@code spring.data.redis.*}. 메모리로 켤 때는 Redis에 연결하지 않는다.
 */
@Configuration
public class TempStoreConfig {

	@Bean
	@ConditionalOnProperty(name = "proof.store", havingValue = "redis")
	TempStore redisTempStore(StringRedisTemplate redis) {
		return new RedisTempStore(redis);
	}

	@Bean
	@ConditionalOnProperty(name = "proof.store", havingValue = "memory", matchIfMissing = true)
	TempStore memoryTempStore() {
		return new MemoryTempStore(Clock.systemUTC());
	}
}
