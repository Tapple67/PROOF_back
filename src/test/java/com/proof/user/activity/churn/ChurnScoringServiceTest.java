package com.proof.user.activity.churn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.ObjectMapper;
import com.proof.notification.push.FcmSender;
import com.proof.notification.repository.DeadlineNotifyRepository;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.activity.churn.dto.ChurnRunResult;

/**
 * 이탈 채점 배치 — 로그 모으기(실제 DB) · 대상 고르기 · 저장 · 덮어쓰기 · 7일에 한 번 푸시 · 관리자 API
 * <p>기준일을 먼 미래(2099-03-10)로 잡아 샘플 데이터와 겹치지 않게 한다. FCM은 가짜 전송기.
 */
class ChurnScoringServiceTest extends IntegrationTestSupport {

	private static final LocalDate TODAY = LocalDate.of(2099, 3, 10);
	private static final LocalDateTime NOW = TODAY.atTime(15, 10);

	@Autowired
	private ChurnScoreRepository repository;
	@Autowired
	private DeadlineNotifyRepository tokenRepository;
	@Autowired
	private TransactionTemplate tx;
	@Autowired
	private ObjectMapper mapper;
	@Autowired
	private MockMvc mvc;

	private FakeSender sender;
	private ChurnScoringService service;
	/** 테스트용 개인 회원 21명: [0] 위험 · [1..19] 활동량 1~19 · [20] 대상 아님 */
	private List<Long> u;

	@BeforeEach
	void setUp() {
		sender = new FakeSender();
		service = new ChurnScoringService(repository, tokenRepository, sender, tx,
				ChurnModel.load(mapper, ChurnModel.DEFAULT_RESOURCE), 0.1, true);
		u = new ArrayList<>();
		for (int i = 0; i <= 20; i++) {
			u.add(insertUser("churn" + i + "@test.example.com", "이탈시험" + i, "PERSONAL", null, null));
		}
	}

	/** userId가 TODAY - daysAgo 날 정오에 action을 times번 */
	private void log(long userId, int daysAgo, String action, int times) {
		for (int i = 0; i < times; i++) {
			jdbc.update("insert into user_activity_logs (user_id, action, created_at) values (?, ?, ?)",
					userId, action, TODAY.minusDays(daysAgo).atTime(12, i));
		}
	}

	/**
	 * 회원 20명: u[0]은 9일 전에 오고 6일 쉬다 3일 전 한 번 — 가장 위험.
	 * u[1..19]는 14일 동안 매일, 공고 보기를 i번 (i가 클수록 활동량이 많음).
	 * u[20]은 10일 전이 마지막 → 최근 7일에 없어 대상 아님.
	 */
	private void seed() {
		log(u.get(0), 9, "VISIT", 1);
		log(u.get(0), 3, "VISIT", 1);
		for (int i = 1; i <= 19; i++) {
			for (int d = 1; d <= 14; d++) {
				log(u.get(i), d, "VISIT", 1);
				log(u.get(i), d, "POSTING_VIEW", i);
			}
		}
		log(u.get(20), 10, "VISIT", 1);
		log(u.get(0), 0, "VISIT", 5); // 오늘 활동은 계산에서 빠진다
	}

	private void token(long userId, String token) {
		jdbc.update("insert into push_tokens (user_id, token, platform) values (?, ?, 'ANDROID')", userId, token);
	}

	@Test
	@DisplayName("최근 7일에 활동한 회원만 채점해 저장하고, 위험 상위 10%에게 푸시한다")
	void scoresAndPushes() {
		seed();
		token(u.get(0), "token-risky");
		token(u.get(19), "token-safe");

		ChurnRunResult result = service.run(TODAY, NOW);

		assertThat(result.scored()).isEqualTo(20);
		assertThat(result.risky()).isEqualTo(2); // 순위 0.9 초과 = 20명 중 상위 2명
		List<ChurnScore> rows = repository.findByScoredOn(TODAY);
		assertThat(rows).hasSize(20).extracting(ChurnScore::getUserId).doesNotContain(u.get(20));
		ChurnScore top = rows.stream().filter(r -> r.getUserId().equals(u.get(0))).findFirst().orElseThrow();
		assertThat(top.getRiskRank()).isEqualTo(1.0);
		assertThat(top.getReasons()).isEqualTo("활동량이 적음, 최근 접속한 날이 적음");
		assertThat(top.getFeatures().get("recency")).isEqualTo(3.0); // 오늘 활동은 빠짐
		assertThat(top.getModelVersion()).isEqualTo("v1");

		assertThat(result.pushed()).isEqualTo(1);
		assertThat(sender.calls).hasSize(1);
		assertThat(sender.calls.get(0).tokens()).containsExactly("token-risky");
		assertThat(sender.calls.get(0).data()).containsEntry("type", ChurnScoringService.TYPE);
		assertThat(top.getPushedAt()).isNotNull();
	}

	@Test
	@DisplayName("같은 날 다시 돌리면 덮어쓰고 다시 보내지 않는다 · 7일 안에 받은 회원은 건너뛴다")
	void rerunAndCooldown() {
		seed();
		token(u.get(0), "token-risky");
		service.run(TODAY, NOW);

		ChurnRunResult again = service.run(TODAY, NOW.plusMinutes(5));
		assertThat(repository.findByScoredOn(TODAY)).hasSize(20);
		assertThat(again.pushed()).isZero();
		assertThat(again.alreadyPushed()).isEqualTo(1);
		assertThat(sender.calls).hasSize(1);

		// 6일 뒤 실행이면 오늘 보낸 기록이 보이고, 7일 뒤 실행이면 안 보인다 (from = 실행일 - 6)
		assertThat(repository.findPushedSince(TODAY.plusDays(6).minusDays(6), u)).containsExactly(u.get(0));
		assertThat(repository.findPushedSince(TODAY.plusDays(7).minusDays(6), u)).isEmpty();
	}

	@Test
	@DisplayName("쓸 수 없는 토큰은 지운다")
	void removesInvalidTokens() {
		seed();
		token(u.get(0), "token-dead");
		sender.invalid.add("token-dead");

		ChurnRunResult result = service.run(TODAY, NOW);

		assertThat(result.pushed()).isZero();
		assertThat(jdbc.queryForObject("select count(*) from push_tokens where token = 'token-dead'", Long.class))
				.isZero();
	}

	@Test
	@DisplayName("관리자 API — 위험 목록은 관리자만, 위험 순위 높은 순")
	void adminApi() throws Exception {
		seed();
		service.run(TODAY, NOW);

		mvc.perform(get("/api/v1/admin/churn/risks").param("date", TODAY.toString()).param("limit", "3")
				.header(HttpHeaders.AUTHORIZATION, adminToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.scoredOn").value(TODAY.toString()))
				.andExpect(jsonPath("$.data.users.length()").value(3))
				.andExpect(jsonPath("$.data.users[0].userId").value(u.get(0).intValue()))
				.andExpect(jsonPath("$.data.users[0].riskRank").value(1.0))
				.andExpect(jsonPath("$.data.users[0].reasons[0]").exists());

		mvc.perform(get("/api/v1/admin/churn/risks").header(HttpHeaders.AUTHORIZATION, personalToken()))
				.andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/admin/churn/score").header(HttpHeaders.AUTHORIZATION, personalToken()))
				.andExpect(status().isForbidden());
	}

	record Call(List<String> tokens, String title, String body, Map<String, String> data) {
	}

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
