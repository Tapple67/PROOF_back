package com.proof.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.proof.company.entity.ApprovalStatus;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.dto.UserResponse;
import com.proof.user.entity.UserRole;
import com.proof.user.service.UserService;

/** AUTH-07 내 정보 조회 */
class UserServiceTest extends IntegrationTestSupport {

	@Autowired
	UserService userService;

	@Autowired
	MockMvc mockMvc;

	@Test
	@DisplayName("개인 회원은 company · companyRole이 null")
	void personal() {
		UserResponse me = userService.getMe(1L);

		assertThat(me.userId()).isEqualTo(1L);
		assertThat(me.role()).isEqualTo(UserRole.PERSONAL);
		assertThat(me.email()).isNotBlank();
		assertThat(me.companyRole()).isNull();
		assertThat(me.company()).isNull();
	}

	@Test
	@DisplayName("기업 담당자는 소속 기업과 승인 상태를 함께 준다")
	void companyMember() {
		Long companyId = jdbc.queryForObject("SELECT company_id FROM users WHERE id = 3001", Long.class);
		String companyName = jdbc.queryForObject("SELECT name FROM companies WHERE id = ?", String.class, companyId);

		UserResponse me = userService.getMe(3001L);

		assertThat(me.role()).isEqualTo(UserRole.COMPANY);
		assertThat(me.companyRole()).isNotNull();
		assertThat(me.company().companyId()).isEqualTo(companyId);
		assertThat(me.company().name()).isEqualTo(companyName);
		assertThat(me.company().approvalStatus()).isEqualTo(ApprovalStatus.APPROVED);
	}

	@Test
	@DisplayName("반려된 기업이면 반려 사유와 처리 일시가 보인다")
	void rejectedCompany() {
		long companyId = insertCompany("모노랩스(테스트)", "000-00-00001", "REJECTED", "2026-11-24 09:30:00");
		jdbc.update("UPDATE companies SET review_note = ?, reviewed_at = '2026-11-27 10:00:00' WHERE id = ?",
				"사업자등록증 글자가 흐려 다시 올려 주세요", companyId);
		long userId = insertUser("hr@test.proof", "정하린", "COMPANY", companyId, "HR");

		UserResponse me = userService.getMe(userId);

		assertThat(me.company().approvalStatus()).isEqualTo(ApprovalStatus.REJECTED);
		assertThat(me.company().reviewNote()).isEqualTo("사업자등록증 글자가 흐려 다시 올려 주세요");
		assertThat(me.company().reviewedAt()).isNotNull();
		assertThat(me.company().industry()).isEqualTo("IT · 소프트웨어");
	}

	@Test
	@DisplayName("관리자는 company가 null")
	void admin() {
		UserResponse me = userService.getMe(6001L);
		assertThat(me.role()).isEqualTo(UserRole.ADMIN);
		assertThat(me.company()).isNull();
	}

	@Test
	@DisplayName("없는 회원이면 NOT_FOUND")
	void notFound() {
		assertThatThrownBy(() -> userService.getMe(999_999_999L))
				.isInstanceOf(ProofException.class)
				.extracting(e -> ((ProofException) e).getErrorCode())
				.isEqualTo(ErrorCode.NOT_FOUND);
	}

	@Test
	@DisplayName("로그인 정보가 없으면 401 UNAUTHORIZED (공통 오류 형식)")
	void noLoginUser() throws Exception {
		mockMvc.perform(get("/api/v1/users/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.data").doesNotExist())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}
}
