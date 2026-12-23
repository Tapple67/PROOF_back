package com.proof.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MockMvc;

import com.proof.global.common.PageResponse;
import com.proof.report.dto.ReportResponse;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;
import com.proof.report.service.ReportService;
import com.proof.support.IntegrationTestSupport;

/** 신고 목록 — 샘플 데이터에는 신고와 신고자가 없어서 테스트 안에서 넣는다 */
class ReportServiceTest extends IntegrationTestSupport {

	static final Pageable DEFAULT_PAGE = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

	@Autowired
	ReportService reportService;

	@Autowired
	MockMvc mockMvc;

	long postingReport;
	long analysisReport;
	long deletedTargetReport;
	String postingTitle;
	String analysisTitle;
	String reporterName;
	long reporterId;

	@BeforeEach
	void setUp() {
		jdbc.update("DELETE FROM reports"); // 샘플 데이터의 신고는 빼고 센다 (테스트가 끝나면 롤백)
		Map<String, Object> p = jdbc.queryForMap("SELECT id, org_name, title FROM postings ORDER BY id LIMIT 1");
		Map<String, Object> a = jdbc.queryForMap("SELECT a.id, u.name, p.title FROM analyses a"
				+ " JOIN users u ON u.id = a.user_id JOIN postings p ON p.id = a.posting_id ORDER BY a.id LIMIT 1");
		postingTitle = p.get("org_name") + " · " + p.get("title");
		analysisTitle = a.get("name") + " · " + a.get("title");
		reporterName = "신고자(테스트)";
		reporterId = insertUser("reporter1@test.proof", reporterName, "PERSONAL", null, null);
		long otherReporter = insertUser("reporter2@test.proof", "다른 신고자(테스트)", "PERSONAL", null, null);

		postingReport = insertReport(reporterId, "POSTING", ((Number) p.get("id")).longValue(), "RECEIVED", "2026-11-28 09:30:00");
		analysisReport = insertReport(reporterId, "ANALYSIS", ((Number) a.get("id")).longValue(), "IN_PROGRESS", "2026-11-28 10:00:00");
		deletedTargetReport = insertReport(otherReporter, "POSTING", 999_999_999L, "DONE", "2026-11-27 09:00:00");
		jdbc.update("UPDATE reports SET handle_note = '확인 결과 문제 없음', handled_at = '2026-11-28 11:00:00' WHERE id = ?",
				deletedTargetReport);
	}

	@Test
	@DisplayName("전체 조회 — 최신순, targetTitle · reporter 채우기, 대상 없으면 null")
	void all() {
		PageResponse<ReportResponse> page = reportService.search(null, null, DEFAULT_PAGE);

		assertThat(page.totalElements()).isEqualTo(3);
		assertThat(page.content()).extracting(ReportResponse::reportId)
				.containsExactly(analysisReport, postingReport, deletedTargetReport);

		ReportResponse analysis = page.content().get(0);
		assertThat(analysis.targetType()).isEqualTo(ReportTarget.ANALYSIS);
		assertThat(analysis.targetTitle()).isEqualTo(analysisTitle);

		ReportResponse posting = page.content().get(1);
		assertThat(posting.targetTitle()).isEqualTo(postingTitle);
		assertThat(posting.reporter().userId()).isEqualTo(reporterId);
		assertThat(posting.reporter().name()).isEqualTo(reporterName);
		assertThat(posting.reason()).isEqualTo("마감일 오기재");
		assertThat(posting.memo()).isEqualTo("본문에는 12월 10일 마감으로 적혀 있어요");
		assertThat(posting.handleNote()).isNull();

		ReportResponse deleted = page.content().get(2);
		assertThat(deleted.targetTitle()).isNull();
		assertThat(deleted.status()).isEqualTo(ReportStatus.DONE);
		assertThat(deleted.handleNote()).isEqualTo("확인 결과 문제 없음");
		assertThat(deleted.handledAt()).isNotNull();
	}

	@Test
	@DisplayName("status · targetType 필터")
	void filters() {
		assertThat(reportService.search(ReportStatus.IN_PROGRESS, null, DEFAULT_PAGE).content())
				.extracting(ReportResponse::reportId).containsExactly(analysisReport);
		assertThat(reportService.search(null, ReportTarget.POSTING, DEFAULT_PAGE).content())
				.extracting(ReportResponse::reportId).containsExactly(postingReport, deletedTargetReport);
		assertThat(reportService.search(ReportStatus.RECEIVED, ReportTarget.ANALYSIS, DEFAULT_PAGE).totalElements())
				.isZero();
	}

	@Test
	@DisplayName("N+1 없음 — 목록(신고자 fetch join) · count · 공고 IN · 분석 IN 4번")
	void noNPlusOne() {
		// 신고자와 공고가 모두 다른 신고 10건 — 신고자 · 공고를 한 건씩 따로 조회하면 숫자가 늘어난다
		List<Long> postingIds = jdbc.queryForList("SELECT id FROM postings ORDER BY id LIMIT 10", Long.class);
		for (int i = 0; i < 10; i++) {
			long reporter = insertUser("reporter-n" + i + "@test.proof", "신고자" + i, "PERSONAL", null, null);
			insertReport(reporter, "POSTING", postingIds.get(i), "RECEIVED", "2026-11-29 09:0" + i + ":00");
		}
		Statistics stats = startCountingQueries();

		reportService.search(null, null, DEFAULT_PAGE);

		assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(4);
	}

	@Test
	@DisplayName("API — 기본 sort=createdAt,desc, 잘못된 enum 값은 400")
	void api() throws Exception {
		mockMvc.perform(get("/api/v1/admin/reports").header("Authorization", adminToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.totalElements").value(3))
				.andExpect(jsonPath("$.data.content[0].reportId").value(analysisReport))
				.andExpect(jsonPath("$.data.content[1].targetTitle").value(postingTitle))
				.andExpect(jsonPath("$.data.content[1].reporter.userId").value(reporterId))
				.andExpect(jsonPath("$.data.content[1].createdAt").value("2026-11-28T09:30:00"));
		mockMvc.perform(get("/api/v1/admin/reports").header("Authorization", adminToken()).param("status", "WRONG"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.error.details[0].field").value("status"));
		mockMvc.perform(get("/api/v1/admin/reports").header("Authorization", adminToken()).param("sort", "noSuchField,desc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.details[0].field").value("sort"));
	}

	private long insertReport(long reporterId, String targetType, long targetId, String status, String createdAt) {
		jdbc.update("INSERT INTO reports (reporter_id, target_type, target_id, reason, memo, status, created_at)"
				+ " VALUES (?, ?, ?, '마감일 오기재', '본문에는 12월 10일 마감으로 적혀 있어요', ?, CAST(? AS TIMESTAMP))",
				reporterId, targetType, targetId, status, createdAt);
		return lastId();
	}
}
