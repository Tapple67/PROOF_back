package com.proof.application;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.proof.support.IntegrationTestSupport;

/** 관리자 대시보드의 전체 지원 수 */
class ApplicationAdminTest extends IntegrationTestSupport {

    static final String URL = "/api/v1/admin/applications/summary";

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("관리자 → 제출된 지원 수")
    void total() throws Exception {
        int expected = jdbc.queryForObject("SELECT COUNT(*) FROM applications", Integer.class);

        mockMvc.perform(get(URL).header("Authorization", adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(expected));
    }

    @Test
    @DisplayName("개인 · 기업 → 403, 로그인 안 함 → 401")
    void adminOnly() throws Exception {
        mockMvc.perform(get(URL).header("Authorization", personalToken())).andExpect(status().isForbidden());
        mockMvc.perform(get(URL).header("Authorization", companyToken())).andExpect(status().isForbidden());
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }
}
