package com.proof.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.proof.document.service.DocumentService;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.service.PostingService;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;

import jakarta.persistence.EntityManager;

/** 매칭·첨삭에 쓴 자료와 공고 삭제 (지원에 쓴 것만 막는다) */
class DeleteWithRecordsTest extends IntegrationTestSupport {

    private static final LoginUser COMPANY = new LoginUser(COMPANY_USER_ID, UserRole.COMPANY, COMPANY_ID);

    @Autowired
    private DocumentService documentService;

    @Autowired
    private PostingService postingService;

    @Autowired
    private EntityManager entityManager;

    private long userId;
    private long documentId;
    private long versionId;
    private long chunkId;
    private long postingId;
    private long requirementId;

    @BeforeEach
    void insertRecords() {
        userId = insertUser("delete@example.com", "삭제", "PERSONAL", null, null);
        documentId = jdbc.queryForObject(
                "INSERT INTO documents (user_id, title, doc_type) VALUES (?, '이력서', 'RESUME') RETURNING id",
                Long.class, userId);
        versionId = jdbc.queryForObject("""
                INSERT INTO document_versions (document_id, version_no, file_name, parse_status)
                VALUES (?, 1, 'v1.pdf', 'DONE') RETURNING id
                """, Long.class, documentId);
        chunkId = jdbc.queryForObject(
                "INSERT INTO chunks (version_id, chunk_index, content) VALUES (?, 0, '문단') RETURNING id",
                Long.class, versionId);
        postingId = jdbc.queryForObject("""
                INSERT INTO postings (company_id, org_name, title, status, analysis_status)
                VALUES (?, '테스트 기업', '삭제 테스트 공고', 'OPEN', 'DONE') RETURNING id
                """, Long.class, COMPANY_ID);
        requirementId = jdbc.queryForObject("""
                INSERT INTO requirements (posting_id, posting_version, kind, content)
                VALUES (?, 1, 'REQUIRED', '테스트 코드 작성') RETURNING id
                """, Long.class, postingId);
        jdbc.update("INSERT INTO bookmarks (user_id, posting_id) VALUES (?, ?)", userId, postingId);
        jdbc.update("""
                INSERT INTO cover_letter_feedbacks (version_id, posting_id, posting_version, result)
                VALUES (?, ?, 1, '{}')
                """, versionId, postingId);
    }

    @Test
    void 매칭과_첨삭에_쓴_자료를_지우면_그_기록도_함께_지운다() {
        long analysisId = insertAnalysis();
        long otherAnalysisId = insertOtherUsersAnalysis();

        deleteDocument();

        assertThat(count("documents", "id", documentId)).isZero();
        assertThat(count("chunks", "version_id", versionId)).isZero();
        assertThat(count("analyses", "id", analysisId)).isZero();
        assertThat(count("requirement_results", "analysis_id", analysisId)).isZero();
        assertThat(count("cover_letter_feedbacks", "version_id", versionId)).isZero();
        assertThat(count("analyses", "id", otherAnalysisId)).isOne();
    }

    @Test
    void 지원에_쓴_자료는_지우지_않는다() {
        apply(insertAnalysis());

        assertThatThrownBy(this::deleteDocument)
                .isInstanceOfSatisfying(ProofException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        assertThat(count("chunks", "version_id", versionId)).isOne();
    }

    @Test
    void 매칭에_쓴_공고를_지우면_요건과_매칭_결과도_함께_지운다() {
        long analysisId = insertAnalysis();

        postingService.delete(COMPANY, postingId);

        assertThat(count("postings", "id", postingId)).isZero();
        assertThat(count("requirements", "posting_id", postingId)).isZero();
        assertThat(count("analyses", "id", analysisId)).isZero();
        assertThat(count("bookmarks", "posting_id", postingId)).isZero();
        assertThat(count("cover_letter_feedbacks", "posting_id", postingId)).isZero();
        assertThat(count("chunks", "version_id", versionId)).isOne();
    }

    @Test
    void 지원자가_있는_공고는_지우지_않는다() {
        apply(insertAnalysis());

        assertThatThrownBy(() -> postingService.delete(COMPANY, postingId))
                .isInstanceOfSatisfying(ProofException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        assertThat(count("requirements", "posting_id", postingId)).isOne();
    }

    // 요건별 결과와 문단 근거까지 있는 매칭 결과를 만든다.
    private long insertAnalysis() {
        long analysisId = jdbc.queryForObject("""
                INSERT INTO analyses (user_id, posting_id, posting_version, version_ids, status)
                VALUES (?, ?, 1, jsonb_build_array(?::bigint), 'DONE') RETURNING id
                """, Long.class, userId, postingId, versionId);
        long resultId = jdbc.queryForObject("""
                INSERT INTO requirement_results (analysis_id, requirement_id, verdict)
                VALUES (?, ?, 'CONFIRMED') RETURNING id
                """, Long.class, analysisId, requirementId);
        jdbc.update("""
                INSERT INTO evidences (result_id, source_type, chunk_id, quote, rank_no)
                VALUES (?, 'CHUNK', ?, '문단', 1)
                """, resultId, chunkId);
        return analysisId;
    }

    // 같은 회원이 다른 자료로 만든 매칭 결과는 남아야 한다.
    private long insertOtherUsersAnalysis() {
        return jdbc.queryForObject("""
                INSERT INTO analyses (user_id, posting_id, posting_version, version_ids, status)
                VALUES (?, ?, 1, '[]', 'DONE') RETURNING id
                """, Long.class, userId, postingId);
    }

    private void apply(long analysisId) {
        jdbc.update("INSERT INTO applications (posting_id, user_id, analysis_id) VALUES (?, ?, ?)",
                postingId, userId, analysisId);
    }

    // 실제 삭제 요청처럼 앞에서 읽은 엔티티가 남아 있지 않게 한다.
    private void deleteDocument() {
        entityManager.flush();
        entityManager.clear();
        documentService.delete(userId, documentId);
    }

    private long count(String table, String column, long id) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE " + column + " = ?", Long.class, id);
    }
}
