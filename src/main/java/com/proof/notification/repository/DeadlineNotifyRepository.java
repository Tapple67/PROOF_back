package com.proof.notification.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.proof.notification.entity.PushToken;

/**
 * 관심 공고 마감 알림용 조회 · 기록
 * <p>posting 패키지 파일(Bookmark · Posting)을 건드리지 않으려고 notification 쪽에 둔다 (신고의 공고 비공개와 같은 방식).
 * 쓰기 쿼리는 각자 트랜잭션 — 서비스는 FCM 전송(네트워크)을 DB 트랜잭션 밖에서 한다.
 */
public interface DeadlineNotifyRepository extends JpaRepository<PushToken, Long> {

	/**
	 * 알림 대상 — 게시 중(OPEN)이고 마감이 [from, until) 사이이며 아직 알리지 않은 관심 공고
	 */
	@Query("select b.id as bookmarkId, b.user.id as userId, p.id as postingId,"
			+ " p.orgName as orgName, p.title as title, p.closeAt as closeAt"
			+ " from Bookmark b join b.posting p"
			+ " where p.status = com.proof.posting.entity.PostingStatus.OPEN"
			+ " and p.closeAt >= :from and p.closeAt < :until"
			+ " and b.deadlineNotifiedAt is null"
			+ " order by b.user.id, p.closeAt")
	List<DeadlineTarget> findTargets(@Param("from") LocalDateTime from, @Param("until") LocalDateTime until);

	/** 대상 회원들의 기기 토큰을 IN으로 한 번에 (N+1 방지) */
	@Query("select t.user.id as userId, t.token as token from PushToken t where t.user.id in :userIds")
	List<UserToken> findTokens(@Param("userIds") Collection<Long> userIds);

	/** 보낸 관심 공고에 보낸 시각 기록 — 다음 실행에서 다시 보내지 않게 */
	@Transactional
	@Modifying
	@Query("update Bookmark b set b.deadlineNotifiedAt = :now where b.id in :ids")
	int markNotified(@Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

	/** FCM이 더는 쓸 수 없다고 답한 토큰 삭제 (앱 삭제 등) */
	@Transactional
	@Modifying
	@Query("delete from PushToken t where t.token in :tokens")
	int deleteTokens(@Param("tokens") Collection<String> tokens);

	interface DeadlineTarget {
		Long getBookmarkId();

		Long getUserId();

		Long getPostingId();

		String getOrgName();

		String getTitle();

		LocalDateTime getCloseAt();
	}

	interface UserToken {
		Long getUserId();

		String getToken();
	}
}
