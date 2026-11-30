package com.proof.report.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.report.entity.Report;
import com.proof.report.entity.ReportStatus;
import com.proof.report.entity.ReportTarget;

// table: reports
public interface ReportRepository extends JpaRepository<Report, Long> {

	/**
	 * ADM-06 — 상태 · 대상 종류로 조회 (신고자는 fetch join, INDEX(status, created_at) 사용)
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
	 * ADM-06 — 공고 신고의 대상 제목 재료 (회사명 · 공고명)를 IN으로 한 번에
	 * <p>posting 패키지 파일을 건드리지 않으려고 신고 쪽 Repository에 둔다 (읽기 전용 projection).
	 */
	@Query("select p.id as id, p.orgName as ownerName, p.title as title"
			+ " from Posting p where p.id in :ids")
	List<TargetTitle> findPostingTitles(@Param("ids") Collection<Long> ids);

	/** ADM-06 — 분석 결과 신고의 대상 제목 재료 (회원 이름 · 공고명)를 IN으로 한 번에 */
	@Query("select a.id as id, u.name as ownerName, p.title as title"
			+ " from Analysis a join a.user u join a.posting p where a.id in :ids")
	List<TargetTitle> findAnalysisTitles(@Param("ids") Collection<Long> ids);

	/** 신고 대상 제목 projection — targetTitle = "ownerName · title" */
	interface TargetTitle {
		Long getId();

		String getOwnerName();

		String getTitle();
	}
}
