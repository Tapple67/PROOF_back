package com.proof.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.proof.application.dto.ApplicationSubmitRequest;
import com.proof.application.service.ApplicationService;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingUpdateRequest;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.service.PostingService;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;

/** 기업이 직접 공고를 마감한다 */
class PostingCloseTest extends IntegrationTestSupport {

    private static final LoginUser COMPANY = new LoginUser(COMPANY_USER_ID, UserRole.COMPANY, COMPANY_ID);
    private static final String TITLE = "마감 테스트 공고";

    @Autowired
    private PostingService postingService;

    @Autowired
    private ApplicationService applicationService;

    @Test
    void 마감하면_목록에서_빠지고_지원도_막힌다() {
        long postingId = insertPosting("OPEN");

        postingService.close(COMPANY, postingId);

        assertThat(status(postingId)).isEqualTo("CLOSED");
        assertThat(postingService.list(0, 10, TITLE, "", "", "", "LATEST").getContent()).isEmpty();
        LoginUser applicant = new LoginUser(PERSONAL_ID, UserRole.PERSONAL, null);
        assertError(() -> applicationService.submit(applicant, postingId, new ApplicationSubmitRequest(1L)),
                ErrorCode.CONFLICT);
    }

    @Test
    void 마감일이_없는_공고는_마감하기_전까지_게시_중이다() {
        long postingId = insertPosting("OPEN");

        assertThat(postingService.list(0, 10, TITLE, "", "", "", "LATEST").getContent()).hasSize(1);

        postingService.close(COMPANY, postingId);
        postingService.close(COMPANY, postingId);
        assertThat(status(postingId)).isEqualTo("CLOSED");
    }

    @Test
    void 게시_중인_공고만_마감하고_마감한_공고는_수정할_수_없다() {
        long draftId = insertPosting("DRAFT");
        long closedId = insertPosting("CLOSED");

        assertError(() -> postingService.close(COMPANY, draftId), ErrorCode.CONFLICT);
        assertError(() -> postingService.update(COMPANY, closedId, PostingUpdateRequest.builder()
                .title(TITLE).status(PostingStatus.OPEN).build()), ErrorCode.CONFLICT);
    }

    @Test
    void 다른_기업의_공고는_마감할_수_없다() {
        long postingId = insertPosting("OPEN");
        long otherCompanyId = insertCompany("다른 기업(테스트)", "999-22-00001", "APPROVED", "2026-12-01 09:00:00");
        long otherUserId = insertUser("other-hr@example.com", "다른 담당자", "COMPANY", otherCompanyId, "HR");

        assertError(() -> postingService.close(new LoginUser(otherUserId, UserRole.COMPANY, otherCompanyId), postingId),
                ErrorCode.FORBIDDEN);
        assertThat(status(postingId)).isEqualTo("OPEN");
    }

    private long insertPosting(String status) {
        return jdbc.queryForObject("""
                INSERT INTO postings (company_id, org_name, title, job_category, location, status, analysis_status)
                VALUES (?, '테스트 기업', ?, '백엔드', '서울 성수', ?, 'DONE') RETURNING id
                """, Long.class, COMPANY_ID, TITLE, status);
    }

    private String status(long postingId) {
        return jdbc.queryForObject("SELECT status FROM postings WHERE id = ?", String.class, postingId);
    }

    private static void assertError(ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ProofException.class, exception ->
                assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
