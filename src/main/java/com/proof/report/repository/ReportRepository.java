package com.proof.report.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.report.entity.Report;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;

// table: reports
public interface ReportRepository extends JpaRepository<Report, Long> {

	/**
	 * 상태 · 대상 종류로 조회 (신고자는 fetch join, INDEX(status, created_at) 사용)
	 * <p>status · targetType이 null이면 그 조건은 빼고 조회한다.
	 */
	@Query(value = "select r from Report r join fetch r.reporter"
			+ " where (:status is null or r.status = :status)"
			+ " and (:targetType is null or r.targetType = :targetType)",
			countQuery = "select count(r) from Report r"
					+ " where (:status is null or r.status = :status)"
					+ " and (:targetType is null or r.targetType = :targetType)")
	Page<Report> search(@Param("status") ReportStatus status, @Param("targetType") ReportTarget targetType,
			Pageable pageable);

	/**
	 * 공고 신고의 대상 제목 재료 (회사명 · 공고명)를 IN으로 한 번에
	 * <p>posting 패키지 파일을 건드리지 않으려고 신고 쪽 Repository에 둔다 (읽기 전용 projection).
	 */
	@Query("select p.id as id, p.orgName as ownerName, p.title as title"
			+ " from Posting p where p.id in :ids")
	List<TargetTitle> findPostingTitles(@Param("ids") Collection<Long> ids);

	/** 분석 결과 신고의 대상 제목 재료 (회원 이름 · 공고명)를 IN으로 한 번에 */
	@Query("select a.id as id, u.name as ownerName, p.title as title"
			+ " from Analysis a join a.user u join a.posting p where a.id in :ids")
	List<TargetTitle> findAnalysisTitles(@Param("ids") Collection<Long> ids);

	/** 같은 사람이 같은 대상을 신고했는데 아직 처리 전(DONE이 아님)인 신고가 있는지 — 중복 신고 막기 */
	boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatusNot(Long reporterId, ReportTarget targetType,
			Long targetId, ReportStatus status);

	/** 공고가 있는지 (신고 대상 확인) */
	@Query("select count(p) > 0 from Posting p where p.id = :id")
	boolean existsPosting(@Param("id") Long id);

	/** 분석 결과의 주인(회원 ID) — 분석이 없으면 비어 있다 (본인 분석만 신고할 수 있다) */
	@Query("select a.user.id from Analysis a where a.id = :id")
	Optional<Long> findAnalysisOwnerId(@Param("id") Long id);

	/**
	 * 공고를 비공개(HIDDEN)로 — 신고 처리 때만 쓴다
	 * <p>posting 패키지 파일을 건드리지 않으려고 UPDATE 쿼리로 바로 바꾼다. 바뀐 행 수(0이면 공고 없음)를 돌려준다.
	 * <p>clearAutomatically는 켜지 않는다 — 켜면 같은 트랜잭션에서 바꾼 Report까지 영속성 컨텍스트에서 빠져 저장되지 않는다.
	 */
	@Modifying
	@Query("update Posting p set p.status = com.proof.posting.entity.PostingStatus.HIDDEN where p.id = :id")
	int hidePosting(@Param("id") Long id);

	/** 신고 대상 제목 projection — targetTitle = "ownerName · title" */
	interface TargetTitle {
		Long getId();

		String getOwnerName();

		String getTitle();
	}
}
