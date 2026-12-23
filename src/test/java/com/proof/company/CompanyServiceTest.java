package com.proof.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.web.servlet.MockMvc;

import com.proof.company.dto.CompanyResponse;
import com.proof.company.entity.ApprovalStatus;
import com.proof.company.service.CompanyService;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.PageResponse;
import com.proof.global.common.ProofException;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.CompanyRole;

/** 기업 가입 신청 목록 */
class CompanyServiceTest extends IntegrationTestSupport {

	static final Pageable DEFAULT_PAGE = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "createdAt"));

	@Autowired
	CompanyService companyService;

	@Autowired
	MockMvc mockMvc;

	/** 샘플 데이터의 승인 대기 기업은 빼고 센다 (테스트가 끝나면 롤백) */
	@BeforeEach
	void clearSamplePending() {
		jdbc.update("UPDATE companies SET approval_status = 'APPROVED' WHERE approval_status = 'PENDING'");
	}

	@Test
	@DisplayName("기본은 PENDING만, 오래된 순, 기업별 첫 담당자를 applicant로")
	void pendingDefault() {
		long newer = insertCompany("새싹테크(테스트)", "999-11-00002", "PENDING", "2026-11-25 10:00:00");
		long older = insertCompany("모노랩스(테스트)", "999-11-00001", "PENDING", "2026-11-24 09:30:00");
		long firstHr = insertUser("hr1@test.proof", "정하린", "COMPANY", older, "HR");
		insertUser("dev1@test.proof", "박실무", "COMPANY", older, "PRACTITIONER"); // 두 번째 담당자 — applicant 아님

		PageResponse<CompanyResponse> page = companyService.search(null, null, DEFAULT_PAGE);

		assertThat(page.totalElements()).isEqualTo(2);
		assertThat(page.content()).extracting(CompanyResponse::companyId).containsExactly(older, newer);

		CompanyResponse first = page.content().get(0);
		assertThat(first.approvalStatus()).isEqualTo(ApprovalStatus.PENDING);
		assertThat(first.businessRegNo()).isEqualTo("999-11-00001");
		assertThat(first.applicant().userId()).isEqualTo(firstHr);
		assertThat(first.applicant().name()).isEqualTo("정하린");
		assertThat(first.applicant().email()).isEqualTo("hr1@test.proof");
		assertThat(first.applicant().companyRole()).isEqualTo(CompanyRole.HR);
		assertThat(first.reviewNote()).isNull();
		assertThat(page.content().get(1).applicant()).isNull(); // 담당자가 없는 기업
	}

	@Test
	@DisplayName("ALL이면 상태와 상관없이 전체, 페이지 정보 계산")
	void all() {
		// 한 페이지(20개)를 넘기려고 담당자가 있는 기업 25개를 넣는다 (상태를 섞는다)
		for (int i = 0; i < 25; i++) {
			long id = insertCompany("목록테스트" + i, String.format("999-22-%05d", i), i % 2 == 0 ? "PENDING" : "APPROVED",
					String.format("2026-11-%02d 09:00:00", 1 + i));
			insertUser("list-hr" + i + "@test.proof", "담당자" + i, "COMPANY", id, "HR");
		}
		long approved = jdbc.queryForObject("SELECT COUNT(*) FROM companies", Long.class);

		PageResponse<CompanyResponse> page = companyService.search("ALL", null, DEFAULT_PAGE);

		assertThat(page.totalElements()).isEqualTo(approved);
		assertThat(page.size()).isEqualTo(20);
		assertThat(page.page()).isZero();
		assertThat(page.totalPages()).isEqualTo((int) Math.ceil(approved / 20.0));
		assertThat(page.content()).hasSize(20).allSatisfy(c -> assertThat(c.applicant()).isNotNull());
	}

	@Test
	@DisplayName("N+1 없음 — 목록 · count · 담당자 IN 조회 3번")
	void noNPlusOne() {
		Statistics stats = startCountingQueries();

		companyService.search("ALL", null, DEFAULT_PAGE);

		assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(3);
	}

	@Test
	@DisplayName("keyword는 회사명 · 사업자등록번호 부분 검색")
	void keyword() {
		long id = insertCompany("키워드검색테스트랩", "777-66-55555", "PENDING", "2026-11-24 09:30:00");

		assertThat(companyService.search("PENDING", "검색테스트", DEFAULT_PAGE).content())
				.extracting(CompanyResponse::companyId).containsExactly(id);
		assertThat(companyService.search("ALL", "66-555", DEFAULT_PAGE).content())
				.extracting(CompanyResponse::companyId).containsExactly(id);
		assertThat(companyService.search("APPROVED", "검색테스트", DEFAULT_PAGE).totalElements()).isZero();
	}

	@Test
	@DisplayName("잘못된 status는 VALIDATION_FAILED")
	void invalidStatus() {
		assertThatThrownBy(() -> companyService.search("WRONG", null, DEFAULT_PAGE))
				.isInstanceOf(ProofException.class)
				.extracting(e -> ((ProofException) e).getErrorCode())
				.isEqualTo(ErrorCode.VALIDATION_FAILED);
	}

	@Test
	@DisplayName("API — 공통 응답 · 페이지 형식, 기본 status=PENDING")
	void api() throws Exception {
		insertCompany("모노랩스(테스트)", "999-11-00001", "PENDING", "2026-11-24 09:30:00");

		mockMvc.perform(get("/api/v1/admin/companies").header("Authorization", adminToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.totalElements").value(1))
				.andExpect(jsonPath("$.data.page").value(0))
				.andExpect(jsonPath("$.data.size").value(20))
				.andExpect(jsonPath("$.data.totalPages").value(1))
				.andExpect(jsonPath("$.data.content[0].name").value("모노랩스(테스트)"))
				.andExpect(jsonPath("$.data.content[0].approvalStatus").value("PENDING"))
				.andExpect(jsonPath("$.data.content[0].createdAt").value("2026-11-24T09:30:00"));
	}

	@Test
	@DisplayName("API — 잘못된 status · sort는 400 VALIDATION_FAILED")
	void apiValidation() throws Exception {
		mockMvc.perform(get("/api/v1/admin/companies").header("Authorization", adminToken()).param("status", "WRONG"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.error.details[0].field").value("status"));
		mockMvc.perform(get("/api/v1/admin/companies").header("Authorization", adminToken()).param("sort", "noSuchField,asc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.error.details[0].field").value("sort"));
	}
}
