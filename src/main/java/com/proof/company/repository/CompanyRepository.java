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
	 * <p>status · pattern이 null이면 그 조건은 빼고 조회한다.
	 * <p>pattern은 서비스가 만든 "%키워드%"를 그대로 받는다. concat('%', :keyword, '%')로 쓰면 keyword가 null일 때
	 * PostgreSQL이 그 값을 문자열이 아닌 bytea로 받아 "character varying ~~ bytea" 오류(500)가 난다.
	 * like의 오른쪽에 바로 두면 Hibernate가 컬럼 타입(문자열)으로 맞춰 보낸다.
	 */
	@Query("select c from Company c"
			+ " where (:status is null or c.approvalStatus = :status)"
			+ " and (:pattern is null"
			+ "      or c.name like :pattern"
			+ "      or c.businessRegNo like :pattern)")
	Page<Company> search(@Param("status") ApprovalStatus status, @Param("pattern") String pattern,
			Pageable pageable);
}
