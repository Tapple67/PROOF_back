package com.proof.posting;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.proof.global.security.LoginUser;
import com.proof.posting.entity.PostingAnalysisStatus;
import com.proof.posting.service.PostingService;
import com.proof.posting.service.PostingService.CompanyPostingSummary;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;

/** 기업 채용 홈의 공고 목록 */
class CompanyPostingListTest extends IntegrationTestSupport {

    @Autowired
    private PostingService postingService;

    @Test
    void 공고마다_지원자_수와_새_지원_수를_보여_준다() {
        long postingId = insertPosting("지원자가 있는 공고");
        long emptyId = insertPosting("지원자가 없는 공고");
        apply(postingId, "SUBMITTED");
        apply(postingId, "SUBMITTED");
        apply(postingId, "REVIEWING");

        List<CompanyPostingSummary> postings = list();

        assertThat(find(postings, postingId))
                .extracting(CompanyPostingSummary::applicantCount, CompanyPostingSummary::newApplicantCount,
                        CompanyPostingSummary::jobCategory, CompanyPostingSummary::location)
                .containsExactly(3L, 2L, "백엔드", "서울 성수");
        // 채용 홈이 분석 상태를 보여 주는 데 쓴다.
        assertThat(find(postings, postingId).analysisStatus()).isEqualTo(PostingAnalysisStatus.DONE);
        assertThat(find(postings, emptyId))
                .extracting(CompanyPostingSummary::applicantCount, CompanyPostingSummary::newApplicantCount)
                .containsExactly(0L, 0L);
    }

    @Test
    void 공고가_늘어도_조회_횟수는_같다() {
        var stats = startCountingQueries();
        list();
        long before = stats.getPrepareStatementCount();

        for (int i = 0; i < 5; i++) apply(insertPosting("추가 공고 " + i), "SUBMITTED");
        stats = startCountingQueries();
        list();

        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(before);
    }

    @Test
    void 검색어가_없어도_페이지별로_조회된다() {
        insertPosting("검색어 없는 조회");
        LoginUser me = new LoginUser(COMPANY_USER_ID, UserRole.COMPANY, COMPANY_ID);

        assertThat(postingService.listForCompany(me, 0, 10, null, "ALL", "LATEST").getContent()).isNotEmpty();
        assertThat(postingService.listForCompany(me, 0, 10, "검색어 없는", "OPEN", "DEADLINE").getContent()).hasSize(1);
    }

    private List<CompanyPostingSummary> list() {
        return postingService.listForCompany(new LoginUser(COMPANY_USER_ID, UserRole.COMPANY, COMPANY_ID));
    }

    private static CompanyPostingSummary find(List<CompanyPostingSummary> postings, long id) {
        return postings.stream().filter(posting -> posting.id() == id).findFirst().orElseThrow();
    }

    private long insertPosting(String title) {
        return jdbc.queryForObject("""
                INSERT INTO postings (company_id, org_name, title, job_category, location, status, analysis_status)
                VALUES (?, '테스트 기업', ?, '백엔드', '서울 성수', 'OPEN', 'DONE') RETURNING id
                """, Long.class, COMPANY_ID, title);
    }

    private void apply(long postingId, String status) {
        long userId = insertUser("applicant-" + System.nanoTime() + "@example.com", "지원자", "PERSONAL", null, null);
        Long analysisId = jdbc.queryForObject("""
                INSERT INTO analyses (user_id, posting_id, posting_version, version_ids, status)
                VALUES (?, ?, 1, '[]', 'DONE') RETURNING id
                """, Long.class, userId, postingId);
        jdbc.update("INSERT INTO applications (posting_id, user_id, analysis_id, status) VALUES (?, ?, ?, ?)",
                postingId, userId, analysisId, status);
    }
}
