package com.proof.user.service;

import java.time.Duration;
import java.util.Locale;

import org.springframework.stereotype.Service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.store.TempStore;

import lombok.RequiredArgsConstructor;

/**
 * 비밀번호 로그인 시도 제한 — 같은 이메일로 15분 안에 5번까지 (무차별 대입 막기)
 * <p>{@link TempStore}에 {@code login:try:{이메일}}로 센다. 처음 시도한 때부터 15분이 지나면 저장소가 지운다.
 * <p>비밀번호를 비교하기 전에 먼저 센다 (INCR). 동시에 많이 보내도 5번까지만 비교된다. 로그인에 성공하면 지운다.
 */
@Service
@RequiredArgsConstructor
public class LoginAttemptService {

	static final int MAX_ATTEMPTS = 5;
	static final Duration WINDOW = Duration.ofMinutes(15);
	private static final String KEY = "login:try:";

	private final TempStore store;

	/** 시도 한 번을 센다 — 5번을 넘었으면 LOGIN_LOCKED (429) */
	public void check(String email) {
		if (store.increment(key(email), WINDOW) > MAX_ATTEMPTS) {
			throw new ProofException(ErrorCode.LOGIN_LOCKED);
		}
	}

	/** 로그인에 성공하면 센 것을 지운다 */
	public void reset(String email) {
		store.delete(key(email));
	}

	private static String key(String email) {
		return KEY + email.trim().toLowerCase(Locale.ROOT);
	}
}
