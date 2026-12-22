package com.proof.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.proof.global.common.ProofException;
import com.proof.notification.dto.AdminPushRequest;
import com.proof.notification.dto.AdminPushRequest.Target;
import com.proof.notification.dto.AdminPushResult;
import com.proof.notification.push.FcmSender;
import com.proof.notification.repository.AdminPushRepository;
import com.proof.notification.repository.DeadlineNotifyRepository;
import com.proof.notification.service.AdminPushService;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.activity.churn.ChurnScoreRepository;

/**
 * 관리자 푸시 — 받는 사람 고르기(전체 · 이탈 위험 · 이메일/번호) · 토큰 없는 회원 · 쓸 수 없는 토큰 · 관리자만
 */
class AdminPushServiceTest extends IntegrationTestSupport {

	@Autowired
	private AdminPushRepository repository;
	@Autowired
	private DeadlineNotifyRepository tokenRepository;
	@Autowired
	private ChurnScoreRepository churnScoreRepository;
	@Autowired
	private MockMvc mvc;

	private final List<List<String>> calls = new ArrayList<>();
	private final List<String> invalid = new ArrayList<>();
	private AdminPushService service;
	private long a;
	private long b;
	private long c;

	@BeforeEach
	void setUp() {
		FcmSender sender = (tokens, title, body, data) -> {
			calls.add(tokens);
			assertThat(data).containsEntry("type", AdminPushService.TYPE);
			List<String> bad = tokens.stream().filter(invalid::contains).toList();
			return new FcmSender.SendResult(tokens.size() - bad.size(), bad);
		};
		service = new AdminPushService(repository, tokenRepository, churnScoreRepository, sender);
		jdbc.update("delete from push_tokens");
		a = insertUser("push-a@test.example.com", "푸시A", "PERSONAL", null, null);
		b = insertUser("push-b@test.example.com", "푸시B", "PERSONAL", null, null);
		c = insertUser("push-c@test.example.com", "푸시C", "PERSONAL", null, null);
		token(a, "a1");
		token(a, "a2");
		token(b, "b1");
	}

	private void token(long userId, String token) {
		jdbc.update("insert into push_tokens (user_id, token, platform) values (?, ?, 'ANDROID')", userId, token);
	}

	private AdminPushRequest req(Target target, List<Long> ids, List<String> emails) {
		return new AdminPushRequest(target, ids, emails, "공지", "내용");
	}

	@Test
	@DisplayName("전체 — 기기를 등록한 회원마다 한 번씩, 그 회원의 기기 모두에")
	void all() {
		AdminPushResult r = service.send(req(Target.ALL, null, null));

		assertThat(r.targetUsers()).isEqualTo(2);
		assertThat(r.pushedUsers()).isEqualTo(2);
		assertThat(r.sent()).isEqualTo(3);
		assertThat(calls).containsExactlyInAnyOrder(List.of("a1", "a2"), List.of("b1"));
	}

	@Test
	@DisplayName("고른 회원 — 이메일(대소문자 무시)과 번호를 같이, 토큰 없는 회원과 없는 이메일은 따로 알려 준다")
	void users() {
		AdminPushResult r = service.send(req(Target.USERS, List.of(c), List.of("PUSH-B@test.example.com", "nobody@x.com")));

		assertThat(r.targetUsers()).isEqualTo(2);
		assertThat(r.pushedUsers()).isEqualTo(1);
		assertThat(r.noToken()).isEqualTo(1);
		assertThat(r.unknownEmails()).containsExactly("nobody@x.com");
		assertThat(calls).containsExactly(List.of("b1"));
	}

	@Test
	@DisplayName("고른 회원이 없으면 400")
	void usersEmpty() {
		assertThatThrownBy(() -> service.send(req(Target.USERS, List.of(), List.of(" "))))
				.isInstanceOf(ProofException.class);
	}

	@Test
	@DisplayName("이탈 위험 — 가장 최근 채점에서 위험 순위 0.9 초과 회원만")
	void churnRisk() {
		LocalDate day = LocalDate.of(2099, 3, 10);
		score(a, day.minusDays(1), 0.99); // 예전 채점 → 아님
		score(a, day, 0.5);
		score(b, day, 0.95);

		AdminPushResult r = service.send(req(Target.CHURN_RISK, null, null));

		assertThat(r.targetUsers()).isEqualTo(1);
		assertThat(calls).containsExactly(List.of("b1"));
	}

	private void score(long userId, LocalDate day, double rank) {
		jdbc.update("insert into churn_scores (user_id, scored_on, score, risk_rank, features, model_version)"
				+ " values (?, ?, 0.5, ?, '{}'::jsonb, 'v1')", userId, day, rank);
	}

	@Test
	@DisplayName("쓸 수 없는 토큰은 지운다")
	void invalidToken() {
		invalid.add("a2");
		AdminPushResult r = service.send(req(Target.ALL, null, null));

		assertThat(r.removedTokens()).isEqualTo(1);
		assertThat(r.sent()).isEqualTo(2);
		assertThat(jdbc.queryForObject("select count(*) from push_tokens where token = 'a2'", Long.class)).isZero();
	}

	@Test
	@DisplayName("API — 관리자만, 제목 · 본문 필수")
	void api() throws Exception {
		mvc.perform(post("/api/v1/admin/push/send").header(HttpHeaders.AUTHORIZATION, personalToken())
				.contentType(MediaType.APPLICATION_JSON).content("{\"target\":\"ALL\",\"title\":\"t\",\"body\":\"b\"}"))
				.andExpect(status().isForbidden());
		mvc.perform(post("/api/v1/admin/push/send").header(HttpHeaders.AUTHORIZATION, adminToken())
				.contentType(MediaType.APPLICATION_JSON).content("{\"target\":\"ALL\",\"title\":\"\",\"body\":\"b\"}"))
				.andExpect(status().isBadRequest());
		mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/push/summary")
				.header(HttpHeaders.AUTHORIZATION, adminToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.usersWithToken").value(2));
	}

}
