package com.proof.notification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.proof.notification.dto.DeadlineNotifyResult;
import com.proof.notification.push.FcmSender;
import com.proof.notification.repository.DeadlineNotifyRepository;
import com.proof.notification.service.DeadlineNotifyService;
import com.proof.support.IntegrationTestSupport;

/**
 * 관심 공고 마감 알림 — 대상 고르기 · 보낸 시각 기록 · 중복 미발송 · 쓸 수 없는 토큰 삭제
 * <p>FCM은 가짜 전송기로 바꿔 끼운다. 기준 시각을 먼 미래(2099년)로 잡아 더미 공고와 겹치지 않게 한다.
 */
class DeadlineNotifyServiceTest extends IntegrationTestSupport {

	private static final LocalDateTime NOW = LocalDateTime.of(2099, 3, 10, 15, 0);

	@Autowired
	private DeadlineNotifyRepository repository;

	private FakeSender sender;
	private DeadlineNotifyService service;
	private List<Long> postings;

	@BeforeEach
	void setUp() {
		sender = new FakeSender();
		service = new DeadlineNotifyService(repository, sender);
		// 개인 회원 1이 아직 관심 저장하지 않은 공고 4개를 시험용으로 쓴다
		postings = jdbc.queryForList("select id from postings where id not in"
				+ " (select posting_id from bookmarks where user_id = ?) order by id limit 4", Long.class, PERSONAL_ID);
	}

	private void posting(int i, LocalDateTime closeAt, String status) {
		jdbc.update("update postings set close_at = ?, status = ? where id = ?", closeAt, status, postings.get(i));
	}

	private void bookmark(long userId, int i) {
		jdbc.update("insert into bookmarks (user_id, posting_id) values (?, ?)", userId, postings.get(i));
	}

	private void token(long userId, String token) {
		jdbc.update("insert into push_tokens (user_id, token, platform) values (?, ?, 'ANDROID')", userId, token);
	}

	private LocalDateTime notifiedAt(int i) {
		return jdbc.queryForObject("select deadline_notified_at from bookmarks where user_id = ? and posting_id = ?",
				LocalDateTime.class, PERSONAL_ID, postings.get(i));
	}

	@Test
	@DisplayName("3일 뒤 날짜까지 마감하는 게시 중 관심 공고만 회원의 기기로 보내고, 보낸 시각을 남긴다")
	void sendsOnlyTargets() {
		posting(0, NOW.plusDays(2).withHour(18), "OPEN"); // D-2 → 대상
		posting(1, NOW.toLocalDate().plusDays(4).atStartOfDay(), "OPEN"); // D-4 00:00 → 아님
		posting(2, NOW.minusHours(1), "OPEN"); // 이미 마감 시각 지남 → 아님
		posting(3, NOW.plusDays(1), "CLOSED"); // 마감 처리된 공고 → 아님
		for (int i = 0; i < 4; i++) {
			bookmark(PERSONAL_ID, i);
		}
		token(PERSONAL_ID, "token-a");
		token(PERSONAL_ID, "token-b");

		DeadlineNotifyResult result = service.notifyDeadlines(NOW);

		assertThat(result.targets()).isEqualTo(1);
		assertThat(result.notified()).isEqualTo(1);
		assertThat(result.sent()).isEqualTo(2);
		assertThat(sender.calls).hasSize(1);
		Call call = sender.calls.get(0);
		assertThat(call.tokens()).containsExactlyInAnyOrder("token-a", "token-b");
		assertThat(call.title()).isEqualTo("관심 공고 마감 D-2");
		assertThat(call.body()).endsWith("3월 12일 18:00 마감이에요");
		assertThat(call.data()).containsEntry("postingId", String.valueOf(postings.get(0)))
				.containsEntry("type", DeadlineNotifyService.TYPE);
		assertThat(notifiedAt(0)).isEqualTo(NOW);
		assertThat(notifiedAt(1)).isNull();
	}

	@Test
	@DisplayName("한 번 보낸 관심 공고는 다시 돌려도 보내지 않는다")
	void sendsOnce() {
		posting(0, NOW.plusDays(3), "OPEN");
		bookmark(PERSONAL_ID, 0);
		token(PERSONAL_ID, "token-a");

		service.notifyDeadlines(NOW);
		DeadlineNotifyResult second = service.notifyDeadlines(NOW.plusHours(2));

		assertThat(second.targets()).isZero();
		assertThat(sender.calls).hasSize(1);
	}

	@Test
	@DisplayName("기기 토큰이 없으면 보내지도 기록하지도 않는다 — 토큰이 생기면 다음 실행에 보낸다")
	void noTokenIsNotMarked() {
		posting(0, NOW.plusDays(1), "OPEN");
		bookmark(PERSONAL_ID, 0);

		DeadlineNotifyResult first = service.notifyDeadlines(NOW);
		token(PERSONAL_ID, "token-a");
		DeadlineNotifyResult second = service.notifyDeadlines(NOW.plusHours(1));

		assertThat(first.noToken()).isEqualTo(1);
		assertThat(first.notified()).isZero();
		assertThat(second.notified()).isEqualTo(1);
		assertThat(sender.calls).hasSize(1);
		assertThat(sender.calls.get(0).title()).isEqualTo("관심 공고 마감 D-1");
	}

	@Test
	@DisplayName("FCM이 쓸 수 없다고 한 토큰은 지우고, 한 대라도 보냈으면 기록한다")
	void removesInvalidTokens() {
		posting(0, NOW.plusHours(3), "OPEN");
		bookmark(PERSONAL_ID, 0);
		token(PERSONAL_ID, "token-ok");
		token(PERSONAL_ID, "token-dead");
		sender.invalid.add("token-dead");

		DeadlineNotifyResult result = service.notifyDeadlines(NOW);

		assertThat(result.removedTokens()).isEqualTo(1);
		assertThat(result.notified()).isEqualTo(1);
		assertThat(sender.calls.get(0).title()).isEqualTo("관심 공고 오늘 마감");
		assertThat(jdbc.queryForList("select token from push_tokens where user_id = ?", String.class, PERSONAL_ID))
				.contains("token-ok").doesNotContain("token-dead");
	}

	@Test
	@DisplayName("대상이 여러 회원 · 여러 공고여도 조회는 대상 1번 + 토큰 1번이다 (N+1 없음)")
	void noNPlusOne() {
		for (int i = 0; i < 3; i++) {
			posting(i, NOW.plusDays(1), "OPEN");
			bookmark(PERSONAL_ID, i);
		}
		token(PERSONAL_ID, "token-a");
		var stats = startCountingQueries();

		service.notifyDeadlines(NOW);

		// 대상 조회 1 + 토큰 조회 1 + 기록 UPDATE 1
		assertThat(stats.getPrepareStatementCount()).isEqualTo(3);
		assertThat(sender.calls).hasSize(3);
	}

	record Call(List<String> tokens, String title, String body, Map<String, String> data) {
	}

	/** 가짜 전송기 — 부른 내용을 모아 두고, invalid에 든 토큰은 쓸 수 없다고 답한다 */
	static class FakeSender implements FcmSender {
		final List<Call> calls = new ArrayList<>();
		final List<String> invalid = new ArrayList<>();

		@Override
		public SendResult send(List<String> tokens, String title, String body, Map<String, String> data) {
			calls.add(new Call(tokens, title, body, data));
			List<String> bad = tokens.stream().filter(invalid::contains).toList();
			return new SendResult(tokens.size() - bad.size(), bad);
		}
	}
}
