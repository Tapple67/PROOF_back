package com.proof.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;

import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.proof.global.common.ProofException;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.service.PostingService;
import com.proof.support.IntegrationTestSupport;

/** 구직자 공고 목록의 검색·필터·정렬·페이징 */
class OpenPostingListTest extends IntegrationTestSupport {

    // 다른 공고와 섞이지 않게 이 글자로 검색한다.
    private static final String MARK = "목록시험";

    @Autowired
    private PostingService postingService;

    @Test
    void 게시_중이고_마감되지_않은_공고만_나온다() {
        insert("게시 중", "백엔드", "신입", "정규직", "OPEN", 3);
        insert("마감일 없음", "백엔드", "신입", "정규직", "OPEN", null);
        insert("마감 지남", "백엔드", "신입", "정규직", "OPEN", -1);
        insert("임시 저장", "백엔드", "신입", "정규직", "DRAFT", 3);

        assertThat(titles("", "", "", "LATEST")).containsExactlyInAnyOrder("게시 중", "마감일 없음");
    }

    @Test
    void 조건을_함께_적용한다() {
        insert("A", "백엔드", "신입", "정규직", "OPEN", 3);
        insert("B", "백엔드", "신입·경력", "인턴", "OPEN", 3);
        insert("C", "데이터", "무관", "정규직", "OPEN", 3);
        insert("D", "백엔드", "경력", "정규직", "OPEN", 3);
        insert("E", null, null, null, "OPEN", 3);

        assertThat(titles("", "", "", "LATEST")).hasSize(5);
        assertThat(titles("", "신입", "", "LATEST")).containsExactlyInAnyOrder("A", "B", "C");
        assertThat(titles("", "경력", "", "LATEST")).containsExactlyInAnyOrder("B", "C", "D");
        assertThat(titles("백엔드", "신입", "정규직", "LATEST")).containsExactly("A");
    }

    @Test
    void 마감_임박순에서_마감일이_없으면_맨_뒤에_나온다() {
        insert("없음", "백엔드", "신입", "정규직", "OPEN", null);
        insert("나중", "백엔드", "신입", "정규직", "OPEN", 9);
        insert("먼저", "백엔드", "신입", "정규직", "OPEN", 1);

        assertThat(titles("", "", "", "DEADLINE")).containsExactly("먼저", "나중", "없음");
    }

    @Test
    void 검색어가_없어도_페이지로_나누고_직무와_고용_형태를_보낸다() {
        insert("첫째", "백엔드", "신입", "정규직", "OPEN", 3);
        insert("둘째", "백엔드", "신입", "정규직", "OPEN", 3);

        var page = postingService.list(0, 1, "", "", "", "", "LATEST");
        assertThat(page.getContent()).hasSize(1);
        assertThat(page.getTotalElements()).isGreaterThanOrEqualTo(2);

        assertThat(postingService.list(0, 10, " " + MARK + " ", "", "", "", "LATEST").getContent())
                .extracting(PostingDetailResponse::getJobCategory, PostingDetailResponse::getEmploymentType)
                .containsOnly(Tuple.tuple("백엔드", "정규직"));
    }

    @Test
    void 잘못된_정렬과_페이지는_거절한다() {
        assertThatThrownBy(() -> postingService.list(0, 10, "", "", "", "", "X")).isInstanceOf(ProofException.class);
        assertThatThrownBy(() -> postingService.list(-1, 10, "", "", "", "", "LATEST")).isInstanceOf(ProofException.class);
        assertThatThrownBy(() -> postingService.list(0, 101, "", "", "", "", "LATEST")).isInstanceOf(ProofException.class);
    }

    @Test
    void 목록과_상세에_지원자_수가_나온다() {
        insert("지원 있음", "백엔드", "신입", "정규직", "OPEN", 3);
        insert("지원 없음", "백엔드", "신입", "정규직", "OPEN", 3);
        long postingId = jdbc.queryForObject("SELECT id FROM postings WHERE title = '지원 있음'", Long.class);
        apply(postingId, "SUBMITTED");
        apply(postingId, "REVIEWING");

        assertThat(postingService.list(0, 10, MARK, "", "", "", "LATEST").getContent())
                .extracting(PostingDetailResponse::getTitle, PostingDetailResponse::getApplicantCount)
                .containsExactlyInAnyOrder(Tuple.tuple("지원 있음", 2L), Tuple.tuple("지원 없음", 0L));
        assertThat(postingService.detail(postingId).getApplicantCount()).isEqualTo(2);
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

    private List<String> titles(String job, String career, String employment, String sort) {
        return postingService.list(0, 50, MARK, job, career, employment, sort)
                .map(PostingDetailResponse::getTitle).getContent();
    }

    private void insert(String title, String job, String career, String employment, String status, Integer daysLeft) {
        jdbc.update("""
                INSERT INTO postings (company_id, org_name, title, job_category, career_level, employment_type,
                                      keywords, status, close_at)
                VALUES (?, '테스트 기업', ?, ?, ?, ?, ?, ?, ?)
                """, COMPANY_ID, title, job, career, employment, MARK, status,
                daysLeft == null ? null : LocalDateTime.now().plusDays(daysLeft));
    }
}
