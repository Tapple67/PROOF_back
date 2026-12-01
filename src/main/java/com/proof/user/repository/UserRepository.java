package com.proof.user.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.user.entity.User;

// table: users
public interface UserRepository extends JpaRepository<User, Long> {

	/** 회원 + 소속 기업을 한 번에 조회 (기업 담당자가 아니면 company는 null) */
	@EntityGraph(attributePaths = "company")
	Optional<User> findWithCompanyById(Long id);

	/** 기업별 첫 담당자(가장 먼저 가입한 users.id)를 IN으로 한 번에 조회 */
	@Query("select u from User u where u.company.id in :companyIds"
			+ " and u.id = (select min(u2.id) from User u2 where u2.company.id = u.company.id)")
	List<User> findFirstMembersByCompanyIds(@Param("companyIds") Collection<Long> companyIds);

	boolean existsByEmail(String email);

	/** 로그인 — 이메일로 회원 찾기 (기업 담당자면 소속 기업도 함께) */
	@EntityGraph(attributePaths = "company")
	Optional<User> findWithCompanyByEmail(String email);
}
