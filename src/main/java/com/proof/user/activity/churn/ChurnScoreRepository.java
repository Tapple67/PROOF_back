package com.proof.user.activity.churn;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

// table: churn_scores
public interface ChurnScoreRepository extends JpaRepository<ChurnScore, Long> {

	List<ChurnScore> findByScoredOn(LocalDate scoredOn);

	/** from ~ 오늘 사이에 이탈 방지 푸시를 받은 회원 (다시 보내지 않으려고) */
	@Query("select distinct s.userId from ChurnScore s"
			+ " where s.scoredOn >= :from and s.pushedAt is not null and s.userId in :userIds")
	List<Long> findPushedSince(@Param("from") LocalDate from, @Param("userIds") Collection<Long> userIds);

	/**
	 * 회원 × 날짜(한국 날짜)별 행동 수 · 행동 종류 수 — 기준일 전 days일 (기준일 당일 빼고).
	 * <p>created_at은 한국 시간으로 저장된다 (hibernate.jdbc.time_zone=Asia/Seoul). 날짜는 문자열로 주고받아 시간대 변환을 피한다.
	 */
	@Query(value = "select user_id as userId, to_char(created_at, 'YYYY-MM-DD') as day,"
			+ " count(*) as n, count(distinct action) as types"
			+ " from user_activity_logs"
			+ " where created_at >= cast(:fromDate as date) and created_at < cast(:toDate as date)"
			+ " group by user_id, to_char(created_at, 'YYYY-MM-DD')", nativeQuery = true)
	List<DailyRow> findDaily(@Param("fromDate") String fromDate, @Param("toDate") String toDate);

	/** 우리 서비스에만 있는 행동 5가지의 횟수 — 기준일 전 days일 (기준일 당일 빼고) */
	@Query(value = "select user_id as userId, action as action, count(*) as n from user_activity_logs"
			+ " where created_at >= cast(:fromDate as date) and created_at < cast(:toDate as date)"
			+ " and action in ('DOCUMENT_UPLOAD', 'ANALYSIS_REQUEST', 'FEEDBACK_REQUEST', 'BOOKMARK_ADD', 'APPLY')"
			+ " group by user_id, action", nativeQuery = true)
	List<ActionRow> findActionCounts(@Param("fromDate") String fromDate, @Param("toDate") String toDate);

	/** 날짜의 위험 회원 목록 (위험 순위 높은 순) — 이름은 users에서 (탈퇴했으면 비움) */
	@Query(value = "select s.user_id as userId, u.name as name, s.score as score, s.risk_rank as riskRank,"
			+ " s.reasons as reasons, to_char(s.pushed_at, 'YYYY-MM-DD HH24:MI') as pushedAt,"
			+ " s.held_at is not null as held"
			+ " from churn_scores s left join users u on u.id = s.user_id"
			+ " where s.scored_on = cast(:date as date)"
			+ " order by s.risk_rank desc, s.user_id limit :limit", nativeQuery = true)
	List<RiskRow> findRisks(@Param("date") String date, @Param("limit") int limit);

	/** 그날 위험 순위가 minRank를 넘는 회원 (위험 높은 순) */
	@Query("select s.userId from ChurnScore s where s.scoredOn = :day and s.riskRank > :minRank order by s.riskRank desc")
	List<Long> findRiskyUserIds(@Param("day") LocalDate day, @Param("minRank") double minRank);

	@Query("select max(s.scoredOn) from ChurnScore s")
	LocalDate findLatestScoredOn();

	@Transactional
	@Modifying
	@Query("delete from ChurnScore s where s.scoredOn < :before")
	int deleteOlderThan(@Param("before") LocalDate before);

	interface DailyRow {
		Long getUserId();

		/** yyyy-MM-dd */
		String getDay();

		Long getN();

		Long getTypes();
	}

	interface ActionRow {
		Long getUserId();

		String getAction();

		Long getN();
	}

	interface RiskRow {
		Long getUserId();

		String getName();

		Double getScore();

		Double getRiskRank();

		String getReasons();

		/** yyyy-MM-dd HH:mm (한국 시간), 안 보냈으면 null */
		String getPushedAt();

		Boolean getHeld();
	}
}
