package com.proof.notification.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.notification.dto.AdminPushRequest;
import com.proof.notification.dto.AdminPushResult;
import com.proof.notification.push.FcmSender;
import com.proof.notification.repository.AdminPushRepository;
import com.proof.notification.repository.DeadlineNotifyRepository;
import com.proof.notification.repository.DeadlineNotifyRepository.UserToken;
import com.proof.user.activity.churn.ChurnScoreRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 관리자가 직접 쓰는 푸시 — 받는 사람(전체 · 이탈 위험 회원 · 고른 회원)과 제목 · 본문을 정해 보낸다.
 * <p>알림 data.type = ADMIN (앱은 눌렀을 때 첫 화면을 연다). 회원마다 한 번씩 보낸다 (기기가 여러 대면 그 기기들에 같이).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminPushService {

	public static final String TYPE = "ADMIN";
	/** 이탈 위험 회원 = 가장 최근 채점에서 위험 순위가 이 값을 넘는 회원 (상위 10%) */
	public static final double CHURN_RISK_RANK = 0.9;

	private final AdminPushRepository repository;
	private final DeadlineNotifyRepository tokenRepository;
	private final ChurnScoreRepository churnScoreRepository;
	private final FcmSender fcmSender;

	public long countUsersWithToken() {
		return repository.countUsersWithToken();
	}

	public AdminPushResult send(AdminPushRequest request) {
		List<String> unknownEmails = new ArrayList<>();
		Map<Long, List<String>> tokens = switch (request.target()) {
			case ALL -> group(repository.findAllTokens());
			case CHURN_RISK -> {
				var day = churnScoreRepository.findLatestScoredOn();
				List<Long> ids = day == null ? List.of() : churnScoreRepository.findRiskyUserIds(day, CHURN_RISK_RANK);
				yield ids.isEmpty() ? emptyFor(ids) : withEmpty(ids, group(tokenRepository.findTokens(ids)));
			}
			case USERS -> {
				Set<Long> ids = new LinkedHashSet<>(request.userIds() == null ? List.of() : request.userIds());
				List<String> emails = request.emails() == null ? List.of() : request.emails().stream()
						.filter(e -> e != null && !e.isBlank()).map(e -> e.trim().toLowerCase(Locale.ROOT)).distinct().toList();
				if (!emails.isEmpty()) {
					Map<String, Long> found = repository.findUsersByEmail(emails).stream()
							.collect(Collectors.toMap(u -> u.getEmail().toLowerCase(Locale.ROOT), AdminPushRepository.UserEmail::getId,
									(a, b) -> a));
					for (String e : emails) {
						if (found.containsKey(e)) {
							ids.add(found.get(e));
						} else {
							unknownEmails.add(e);
						}
					}
				}
				if (ids.isEmpty() && unknownEmails.isEmpty()) {
					throw new ProofException(ErrorCode.VALIDATION_FAILED, "받는 회원을 한 명 이상 골라 주세요.");
				}
				yield ids.isEmpty() ? new LinkedHashMap<>() : withEmpty(ids, group(tokenRepository.findTokens(ids)));
			}
		};

		Map<String, String> data = Map.of("type", TYPE);
		Set<String> invalid = new HashSet<>();
		int pushedUsers = 0;
		int noToken = 0;
		int sent = 0;
		for (List<String> userTokens : tokens.values()) {
			if (userTokens.isEmpty()) {
				noToken++;
				continue;
			}
			FcmSender.SendResult r = fcmSender.send(userTokens, request.title().trim(), request.body().trim(), data);
			invalid.addAll(r.invalidTokens());
			sent += r.successCount();
			if (r.successCount() > 0) {
				pushedUsers++;
			}
		}
		int removed = invalid.isEmpty() ? 0 : tokenRepository.deleteTokens(invalid);
		AdminPushResult result = new AdminPushResult(tokens.size(), pushedUsers, noToken, sent, removed, unknownEmails);
		log.info("[관리자 푸시] {} · {}", request.target(), result);
		return result;
	}

	private static Map<Long, List<String>> group(List<UserToken> rows) {
		return rows.stream().collect(Collectors.groupingBy(UserToken::getUserId, LinkedHashMap::new,
				Collectors.mapping(UserToken::getToken, Collectors.toList())));
	}

	/** 토큰이 없는 회원도 "못 보냄"으로 세려고 빈 목록을 넣는다 */
	private static Map<Long, List<String>> withEmpty(Iterable<Long> ids, Map<Long, List<String>> tokens) {
		Map<Long, List<String>> out = new LinkedHashMap<>();
		ids.forEach(id -> out.put(id, tokens.getOrDefault(id, List.of())));
		return out;
	}

	private static Map<Long, List<String>> emptyFor(List<Long> ids) {
		return withEmpty(ids, Map.of());
	}
}
