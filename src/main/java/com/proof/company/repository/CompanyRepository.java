package com.proof.company.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;

// table: companies
public interface CompanyRepository extends JpaRepository<Company, Long> {

	/** 기업 가입 — 같은 사업자등록번호가 이미 있는지 */
	boolean existsByBusinessRegNo(String businessRegNo);

	/** 승인 전 기업 차단 — 이 회사가 해당 승인 상태인지 (기업 API 요청마다 PK로 한 번 조회) */
	boolean existsByIdAndApprovalStatus(Long id, ApprovalStatus approvalStatus);

	/**
	 * 승인 상태 · 키워드(회사명 · 사업자등록번호 부분 일치)로 조회
	 * <p>status · keyword가 null이면 그 조건은 빼고 조회한다.
	 */
	@Query("select c from Company c"
			+ " where (:status is null or c.approvalStatus = :status)"
			+ " and (:keyword is null"
			+ "      or c.name like concat('%', :keyword, '%')"
			+ "      or c.businessRegNo like concat('%', :keyword, '%'))")
	Page<Company> search(@Param("status") ApprovalStatus status, @Param("keyword") String keyword,
			Pageable pageable);
}
