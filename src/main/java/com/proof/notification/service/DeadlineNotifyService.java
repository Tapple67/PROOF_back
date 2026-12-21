package com.proof.notification.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.proof.notification.dto.DeadlineNotifyResult;
import com.proof.notification.push.FcmSender;
import com.proof.notification.repository.DeadlineNotifyRepository;
import com.proof.notification.repository.DeadlineNotifyRepository.DeadlineTarget;
import com.proof.notification.repository.DeadlineNotifyRepository.UserToken;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 관심 공고 마감 알림
 * <p>대상: 게시 중이고 <b>오늘부터 3일 뒤 날짜까지</b> 마감하는, 아직 알리지 않은 관심 공고.
 * 서버가 하루 몇 시간만 켜져 있어 "정확히 D-3"만 보면 빠지는 날이 생기므로 D-3 ~ 오늘 마감을 다 잡고, 한 번만 보낸다.
 * <p>FCM 전송은 DB 트랜잭션 밖에서 한다 (조회 → 전송 → 기록). 기록 전에 서버가 죽으면 다음 실행에 한 번 더 갈 수 있다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeadlineNotifyService {

	/** 마감 며칠 전부터 알릴지 */
	public static final int DAYS_BEFORE = 3;

	/** 알림 data.type — 앱은 postingId만 읽고, type은 구분용 */
	public static final String TYPE = "DEADLINE_D3";

	/** 공고 마감 시각(close_at)은 한국 시간으로 저장돼 있다 */
	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
	private static final DateTimeFormatter CLOSE_FORMAT = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

	private final DeadlineNotifyRepository repository;
	private final FcmSender fcmSender;

	public DeadlineNotifyResult notifyDeadlines() {
		return notifyDeadlines(LocalDateTime.now(SEOUL));
	}

	/** now를 받는 판 — 테스트에서 시각을 정해 부른다 */
	public DeadlineNotifyResult notifyDeadlines(LocalDateTime now) {
		LocalDateTime until = now.toLocalDate().plusDays(DAYS_BEFORE + 1L).atStartOfDay();
		List<DeadlineTarget> targets = repository.findTargets(now, until);
		if (targets.isEmpty()) {
			return DeadlineNotifyResult.EMPTY;
		}

		// 회원별 토큰 (한 번에 조회)
		Set<Long> userIds = targets.stream().map(DeadlineTarget::getUserId).collect(Collectors.toSet());
		Map<Long, List<String>> tokensByUser = repository.findTokens(userIds).stream()
				.collect(Collectors.groupingBy(UserToken::getUserId, LinkedHashMap::new,
						Collectors.mapping(UserToken::getToken, Collectors.toList())));

		List<Long> notified = new ArrayList<>();
		Set<String> invalid = new HashSet<>();
		int noToken = 0;
		int sent = 0;
		for (DeadlineTarget target : targets) {
			List<String> tokens = tokensByUser.getOrDefault(target.getUserId(), List.of()).stream()
					.filter(t -> !invalid.contains(t))
					.toList();
			if (tokens.isEmpty()) {
				noToken++;
				continue;
			}
			FcmSender.SendResult result = fcmSender.send(tokens, title(now, target), body(target),
					Map.of("postingId", String.valueOf(target.getPostingId()), "type", TYPE));
			invalid.addAll(result.invalidTokens());
			sent += result.successCount();
			if (result.successCount() > 0) {
				notified.add(target.getBookmarkId());
			}
		}

		if (!notified.isEmpty()) {
			repository.markNotified(notified, now);
		}
		int removed = invalid.isEmpty() ? 0 : repository.deleteTokens(invalid);
		DeadlineNotifyResult result = new DeadlineNotifyResult(targets.size(), notified.size(), noToken, sent, removed);
		log.info("[마감 알림] {}", result);
		return result;
	}

	/** 제목: "관심 공고 마감 D-2" · 오늘 마감이면 "관심 공고 오늘 마감" */
	static String title(LocalDateTime now, DeadlineTarget target) {
		long days = ChronoUnit.DAYS.between(now.toLocalDate(), target.getCloseAt().toLocalDate());
		return days <= 0 ? "관심 공고 오늘 마감" : "관심 공고 마감 D-" + days;
	}

	/** 본문: "하이브소프트 · 주니어 서버 개발자 — 12월 23일 18:00 마감이에요" */
	static String body(DeadlineTarget target) {
		return target.getOrgName() + " · " + target.getTitle() + " — "
				+ target.getCloseAt().format(CLOSE_FORMAT) + " 마감이에요";
	}
}
