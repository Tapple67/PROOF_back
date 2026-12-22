package com.proof.global.store;

import java.time.Duration;
import java.util.Optional;

/**
 * 잠깐 쓰고 버리는 값을 두는 저장소 — 키 → 문자열 값, 값마다 유효 시간(TTL)이 있다.
 * <p>로그인 토큰 · 인증번호 · 횟수 제한처럼 DB에 남길 필요는 없지만 서버를 다시 켜도 남아야 하는 값에 쓴다.
 * <ul>
 *   <li>{@code proof.store=redis} → {@link RedisTempStore} (서버가 여러 대여도 공유, 재시작해도 남음)</li>
 *   <li>{@code proof.store=memory} (기본) → {@link MemoryTempStore} (Redis 없이 개발 · 테스트)</li>
 * </ul>
 * <p>유효 시간이 지난 값은 없는 것으로 본다. 지우는 일은 저장소가 알아서 한다.
 */
public interface TempStore {

	/** 값을 넣는다 (있으면 덮어쓰고 유효 시간도 새로) */
	void set(String key, String value, Duration ttl);

	/** 없을 때만 넣는다 — 넣었으면 true, 이미 있으면 false (Redis SET NX) */
	boolean setIfAbsent(String key, String value, Duration ttl);

	Optional<String> get(String key);

	/** 꺼내면서 지운다 — 같은 키를 동시에 꺼내도 한 쪽만 값을 받는다 (Redis GETDEL) */
	Optional<String> getAndDelete(String key);

	/** 지운다. 없어도 오류 아님 */
	void delete(String key);

	/** 값이 expected와 같을 때만 지운다 — 그사이 새 값으로 바뀌었으면 그대로 둔다 */
	boolean deleteIfEquals(String key, String expected);

	/**
	 * 숫자를 1 올리고 올린 값을 돌려준다. 키가 없으면 1부터, 그때만 유효 시간을 건다 (Redis INCR + PEXPIRE)
	 * <p>동시에 불려도 한 번씩 정확히 센다.
	 */
	long increment(String key, Duration ttl);
}
