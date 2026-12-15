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
    // 같은 회원이 이미 저장한 관심 공고는 기존 행을 유지
    @Modifying
    @Query(value = """
            INSERT INTO bookmarks (user_id, posting_id)
            VALUES (:userId, :postingId)
            ON CONFLICT (user_id, posting_id) DO NOTHING
            """, nativeQuery = true)
    void saveBookmark(@Param("userId") Long userId, @Param("postingId") Long postingId);

    // 로그인 회원의 관심 공고 중 게시 중인 공고만 최근 저장한 순서로 조회
    @Query("""
            select p
            from Bookmark b
            join b.posting p
            where b.user.id = :userId
              and p.status = com.proof.posting.entity.PostingStatus.OPEN
            order by b.createdAt desc, b.id desc
            """)
    List<Posting> findPostingsByUserId(@Param("userId") Long userId);

    // 해당 회원이 저장한 관심 공고 한 건을 해제한다.
    @Modifying
    @Query("""
            delete from Bookmark b
            where b.user.id = :userId
              and b.posting.id = :postingId
            """)
    void deleteBookmark(@Param("userId") Long userId, @Param("postingId") Long postingId);
}
