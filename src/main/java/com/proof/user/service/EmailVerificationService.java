package com.proof.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.store.MemoryTempStore;
import com.proof.global.store.TempStore;
import com.proof.user.repository.UserRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * 가입 이메일 인증번호 — 6자리 번호를 메일로 보내고, 맞게 입력하면 잠깐 동안 "인증됨"으로 둔다.
 * <p>번호와 인증 상태는 {@link TempStore}(Redis 또는 서버 메모리)에 둔다. 만료된 값은 저장소가 지운다.
 * <ul>
 *   <li>번호는 10분 동안 유효, 틀리면 5번까지 — {@code ev:code:{이메일}} · {@code ev:try:{이메일}}</li>
 *   <li>같은 이메일로 다시 보내기는 1분 뒤부터 — {@code ev:resend:{이메일}}</li>
 *   <li>인증되면 30분 안에 가입을 마쳐야 한다 — {@code ev:ok:{이메일}}</li>
 *   <li>메일은 다른 스레드에서 보낸다 — 응답이 먼저 나가므로 보내기 실패는 로그로만 남고, 번호를 지워 바로 다시 받게 한다</li>
 * </ul>
 * <p>틀린 횟수는 비교하기 전에 먼저 올린다 (INCR). 틀린 번호를 동시에 많이 보내도 5번까지만 비교된다.
 */
@Slf4j
@Service
public class EmailVerificationService {

	static final Duration CODE_VALIDITY = Duration.ofMinutes(10);
	static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
	static final Duration VERIFIED_VALIDITY = Duration.ofMinutes(30);
	static final int MAX_ATTEMPTS = 5;

	private static final String CODE = "ev:code:";
	private static final String TRIES = "ev:try:";
	private static final String RESEND = "ev:resend:";
	private static final String VERIFIED = "ev:ok:";

	private final VerificationMailSender mailSender;
	private final UserRepository userRepository;
	private final TempStore store;
	private final SecureRandom random = new SecureRandom();

	@Autowired
	public EmailVerificationService(VerificationMailSender mailSender, UserRepository userRepository,
			TempStore store) {
		this.mailSender = mailSender;
		this.userRepository = userRepository;
		this.store = store;
	}

	/** 테스트에서 시간을 움직이려고 Clock을 받는다 (메모리 저장소) */
	EmailVerificationService(VerificationMailSender mailSender, UserRepository userRepository, Clock clock) {
		this(mailSender, userRepository, new MemoryTempStore(clock));
	}

	/** 인증번호 보내기 */
	public void sendCode(String rawEmail) {
		String email = normalize(rawEmail);

		// 1. 이미 가입된 이메일이면 번호를 보내지 않는다
		if (userRepository.existsByEmail(email)) {
			throw new ProofException(ErrorCode.EMAIL_DUPLICATED);
		}

		// 2. 너무 자주 보내지 않게 — 1분짜리 표시를 "없을 때만" 넣는다. 동시에 눌러도 한 번만 통과
		if (!store.setIfAbsent(RESEND + email, "1", RESEND_INTERVAL)) {
			throw new ProofException(ErrorCode.VERIFICATION_TOO_MANY_REQUESTS);
		}

		// 3. 새 번호를 저장하고(틀린 횟수는 처음부터), 메일은 메일 전용 스레드에 맡긴다 (응답은 기다리지 않음)
		//    나중에 못 보낸 것으로 끝나면 그 번호와 1분 표시를 지워서 바로 다시 받을 수 있게 한다
		String code = String.format("%06d", random.nextInt(1_000_000));
		store.set(CODE + email, code, CODE_VALIDITY);
		store.delete(TRIES + email);
		mailSender.send(email, code).exceptionally(e -> {
			if (store.deleteIfEquals(CODE + email, code)) {
				store.delete(RESEND + email);
			}
			log.warn("인증 메일을 보내지 못해 번호를 취소했습니다: {}", email, e);
			return null;
		});
	}

	/** 인증번호 확인 — 맞으면 30분 동안 인증된 이메일로 둔다 */
	public void verify(String rawEmail, String code) {
		String email = normalize(rawEmail);

		// 1. 보낸 번호가 없거나 만료
		String sent = store.get(CODE + email)
				.orElseThrow(() -> new ProofException(ErrorCode.INVALID_VERIFICATION_CODE));

		// 2. 비교하기 전에 시도 횟수부터 올린다. 5번을 넘으면 그 번호는 버린다
		long tries = store.increment(TRIES + email, CODE_VALIDITY);
		if (tries > MAX_ATTEMPTS) {
			discardCode(email);
			throw new ProofException(ErrorCode.INVALID_VERIFICATION_CODE);
		}
		if (!sameCode(sent, code)) {
			if (tries == MAX_ATTEMPTS) {
				discardCode(email);
			}
			throw new ProofException(ErrorCode.INVALID_VERIFICATION_CODE);
		}

		// 3. 맞으면 번호는 지우고 인증 상태로
		discardCode(email);
		store.set(VERIFIED + email, "1", VERIFIED_VALIDITY);
	}

	/** 가입 직전 검사 — 인증되지 않았으면 EMAIL_NOT_VERIFIED */
	public void requireVerified(String rawEmail) {
		if (store.get(VERIFIED + normalize(rawEmail)).isEmpty()) {
			throw new ProofException(ErrorCode.EMAIL_NOT_VERIFIED);
		}
	}

	/** 가입이 끝나면 인증 상태를 지운다 (한 번 인증으로 한 번만 가입) */
	public void consume(String rawEmail) {
		store.delete(VERIFIED + normalize(rawEmail));
	}

	private void discardCode(String email) {
		store.delete(CODE + email);
		store.delete(TRIES + email);
	}

	private static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	/** 걸리는 시간으로 번호를 짐작하지 못하게 항상 끝까지 비교한다 */
	private static boolean sameCode(String expected, String actual) {
		if (actual == null) {
			return false;
		}
		return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
				actual.trim().getBytes(StandardCharsets.UTF_8));
	}
}
