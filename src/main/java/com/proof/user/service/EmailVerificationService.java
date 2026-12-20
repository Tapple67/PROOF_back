package com.proof.user.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.user.repository.UserRepository;

import lombok.extern.slf4j.Slf4j;

/**
 * 가입 이메일 인증번호 — 6자리 번호를 메일로 보내고, 맞게 입력하면 잠깐 동안 "인증됨"으로 둔다.
 * <p>번호와 인증 상태는 서버 메모리에만 둔다 (Refresh Token과 같은 방식). 서버를 다시 켜면 처음부터 다시 받는다.
 * <ul>
 *   <li>번호는 10분 동안 유효, 틀리면 5번까지</li>
 *   <li>같은 이메일로 다시 보내기는 1분 뒤부터</li>
 *   <li>인증되면 30분 안에 가입을 마쳐야 한다</li>
 *   <li>메일은 다른 스레드에서 보낸다 — 응답이 먼저 나가므로 보내기 실패는 로그로만 남고, 번호를 지워 바로 다시 받게 한다</li>
 * </ul>
 */
@Slf4j
@Service
public class EmailVerificationService {

	static final Duration CODE_VALIDITY = Duration.ofMinutes(10);
	static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
	static final Duration VERIFIED_VALIDITY = Duration.ofMinutes(30);
	static final int MAX_ATTEMPTS = 5;

	private final VerificationMailSender mailSender;
	private final UserRepository userRepository;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	/** 이메일 → 보낸 번호 */
	private final Map<String, PendingCode> pending = new ConcurrentHashMap<>();
	/** 이메일 → 인증이 유효한 마지막 시각 */
	private final Map<String, Instant> verified = new ConcurrentHashMap<>();

	@Autowired
	public EmailVerificationService(VerificationMailSender mailSender, UserRepository userRepository) {
		this(mailSender, userRepository, Clock.systemUTC());
	}

	/** 테스트에서 시간을 움직이려고 Clock을 받는다 */
	EmailVerificationService(VerificationMailSender mailSender, UserRepository userRepository, Clock clock) {
		this.mailSender = mailSender;
		this.userRepository = userRepository;
		this.clock = clock;
	}

	/** 인증번호 보내기 */
	public void sendCode(String rawEmail) {
		String email = normalize(rawEmail);
		Instant now = clock.instant();
		removeExpired(now);

		// 1. 이미 가입된 이메일이면 번호를 보내지 않는다
		if (userRepository.existsByEmail(email)) {
			throw new ProofException(ErrorCode.EMAIL_DUPLICATED);
		}

		// 2. 너무 자주 보내지 않게
		PendingCode last = pending.get(email);
		if (last != null && now.isBefore(last.sentAt().plus(RESEND_INTERVAL))) {
			throw new ProofException(ErrorCode.VERIFICATION_TOO_MANY_REQUESTS);
		}

		// 3. 새 번호를 저장하고, 메일은 메일 전용 스레드에 맡긴다 (응답은 기다리지 않음)
		//    나중에 못 보낸 것으로 끝나면 그 번호만 지워서 1분을 기다리지 않고 바로 다시 받을 수 있게 한다
		String code = String.format("%06d", random.nextInt(1_000_000));
		PendingCode created = new PendingCode(code, now, now.plus(CODE_VALIDITY), 0);
		pending.put(email, created);
		mailSender.send(email, code).exceptionally(e -> {
			pending.remove(email, created);
			log.warn("인증 메일을 보내지 못해 번호를 취소했습니다: {}", email, e);
			return null;
		});
	}

	/** 인증번호 확인 — 맞으면 30분 동안 인증된 이메일로 둔다 */
	public void verify(String rawEmail, String code) {
		String email = normalize(rawEmail);
		Instant now = clock.instant();
		PendingCode sent = pending.get(email);

		// 1. 보낸 번호가 없거나 만료
		if (sent == null || !now.isBefore(sent.expiresAt())) {
			pending.remove(email);
			throw new ProofException(ErrorCode.INVALID_VERIFICATION_CODE);
		}

		// 2. 틀리면 횟수를 늘리고, 5번 틀리면 그 번호는 버린다
		if (!sameCode(sent.code(), code)) {
			PendingCode failed = sent.failed();
			if (failed.attempts() >= MAX_ATTEMPTS) {
				pending.remove(email);
			} else {
				pending.put(email, failed);
			}
			throw new ProofException(ErrorCode.INVALID_VERIFICATION_CODE);
		}

		// 3. 맞으면 번호는 지우고 인증 상태로
		pending.remove(email);
		verified.put(email, now.plus(VERIFIED_VALIDITY));
	}

	/** 가입 직전 검사 — 인증되지 않았으면 EMAIL_NOT_VERIFIED */
	public void requireVerified(String rawEmail) {
		String email = normalize(rawEmail);
		Instant until = verified.get(email);
		if (until == null || !clock.instant().isBefore(until)) {
			verified.remove(email);
			throw new ProofException(ErrorCode.EMAIL_NOT_VERIFIED);
		}
	}

	/** 가입이 끝나면 인증 상태를 지운다 (한 번 인증으로 한 번만 가입) */
	public void consume(String rawEmail) {
		verified.remove(normalize(rawEmail));
	}

	private void removeExpired(Instant now) {
		pending.values().removeIf(p -> !now.isBefore(p.expiresAt()));
		verified.values().removeIf(until -> !now.isBefore(until));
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

	private record PendingCode(String code, Instant sentAt, Instant expiresAt, int attempts) {
		PendingCode failed() {
			return new PendingCode(code, sentAt, expiresAt, attempts + 1);
		}
	}
}
