package com.proof.posting.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.posting.entity.Bookmark;
import com.proof.posting.entity.Posting;

// table: bookmarks
public interface BookmarkRepository extends JpaRepository<Bookmark, Long> {
    // 회원과 공고 조합을 저장하고 있으면 기존 행을 유지
    @Modifying
    @Query(value = """
            INSERT INTO bookmarks (user_id, posting_id)
            VALUES (:userId, :postingId)
            ON CONFLICT (user_id, posting_id) DO NOTHING
            """, nativeQuery = true)
    void saveBookmark(
            @Param("userId") Long userId,
            @Param("postingId") Long postingId);
    // 해당 회원이 북마크한 공고를 조회한다.
    @Query("""
            select b.posting
            from Bookmark b
            where b.user.id = :userId
            """)
    List<Posting> findPostingsByUserId(@Param("userId") Long userId);
    // 로그인한 회원이 해당 공고에 저장한 북마크 한 건만 삭제
    @Modifying
    @Query("""
            delete from Bookmark b
            where b.user.id = :userId
            and b.posting.id = :postingId
            """)
    void deleteBookmark(
            @Param("userId") Long userId,
            @Param("postingId") Long postingId);
}
