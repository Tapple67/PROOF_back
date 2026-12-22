package com.proof.user.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.proof.support.IntegrationTestSupport;

/** 진짜 컨트롤러에 Aspect가 걸리는지 · 90일 지난 로그를 실제 DB에서 지우는지 */
class ActivityLogIntegrationTest extends IntegrationTestSupport {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private UserActivityLogRepository repository;

	@MockitoBean
	private ActivityLogWriter writer;

	@Test
	@DisplayName("개인 회원이 내 정보를 부르면 접속(VISIT)으로 남긴다")
	void personalVisit() throws Exception {
		mockMvc.perform(get("/api/v1/users/me").header("Authorization", personalToken()))
				.andExpect(status().isOk());
		verify(writer).write(PERSONAL_ID, ActivityType.VISIT, null);
	}

	@Test
	@DisplayName("기업 회원 요청은 남기지 않는다")
	void companyNotRecorded() throws Exception {
		mockMvc.perform(get("/api/v1/users/me").header("Authorization", companyToken()))
				.andExpect(status().isOk());
		verify(writer, never()).write(anyLong(), any(), any());
	}

	@Test
	@DisplayName("보관 기간(90일)이 지난 로그만 지운다")
	void cleanup() {
		repository.save(UserActivityLog.of(PERSONAL_ID, ActivityType.CHAT, null));
		repository.save(UserActivityLog.of(PERSONAL_ID, ActivityType.POSTING_VIEW, 5L));
		repository.flush();
		jdbc.update("UPDATE user_activity_logs SET created_at = TIMESTAMP '2026-09-01 00:00:00' WHERE action = 'CHAT' AND user_id = ?", PERSONAL_ID);
		long before = repository.count();

		Clock dec21 = Clock.fixed(Instant.parse("2026-12-21T01:00:00Z"), ZoneId.of("Asia/Seoul"));
		int deleted = new ActivityLogCleanupJob(repository, 90, dec21).run(); // 기준: 9월 22일

		assertThat(deleted).isGreaterThanOrEqualTo(1);
		assertThat(repository.count()).isEqualTo(before - deleted);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_activity_logs WHERE action = 'POSTING_VIEW' AND user_id = ? AND target_id = 5",
				Long.class, PERSONAL_ID)).isEqualTo(1L);
	}
}
