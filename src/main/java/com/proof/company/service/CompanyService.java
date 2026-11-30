package com.proof.company.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.proof.company.dto.CompanyResponse;
import com.proof.company.entity.ApprovalStatus;
import com.proof.company.entity.Company;
import com.proof.company.repository.CompanyRepository;
import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.PageResponse;
import com.proof.global.common.ProofException;
import com.proof.global.common.SortValidator;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CompanyService {

	/** status 쿼리에서 '전체'를 뜻하는 값 */
	public static final String STATUS_ALL = "ALL";

	/** sort로 쓸 수 있는 필드 */
	private static final Set<String> SORTABLE = Set.of("createdAt", "id", "name", "approvalStatus", "reviewedAt");

	private final CompanyRepository companyRepository;
	private final UserRepository userRepository;

	/**
	 * ADM-03 기업 가입 신청 목록
	 *
	 * @param status  PENDING / APPROVED / REJECTED / ALL (null · 빈 값이면 PENDING)
	 * @param keyword 회사명 · 사업자등록번호 부분 검색 (null · 빈 값이면 조건 없음)
	 */
	public PageResponse<CompanyResponse> search(String status, String keyword, Pageable pageable) {
		SortValidator.requireSortable(pageable, SORTABLE);
		Page<Company> companies = companyRepository.search(parseStatus(status), normalize(keyword), pageable);

		// 기업별 첫 담당자를 IN 한 번으로 모은다 (N+1 방지)
		List<Long> ids = companies.getContent().stream().map(Company::getId).toList();
		Map<Long, User> applicants = ids.isEmpty() ? Map.of()
				: userRepository.findFirstMembersByCompanyIds(ids).stream()
						.collect(Collectors.toMap(u -> u.getCompany().getId(), Function.identity()));

		return PageResponse.from(companies.map(c -> CompanyResponse.of(c, applicants.get(c.getId()))));
	}

	private static ApprovalStatus parseStatus(String status) {
		if (!StringUtils.hasText(status)) {
			return ApprovalStatus.PENDING;
		}
		String s = status.trim().toUpperCase();
		if (STATUS_ALL.equals(s)) {
			return null;
		}
		try {
			return ApprovalStatus.valueOf(s);
		} catch (IllegalArgumentException e) {
			throw new ProofException(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.getMessage(),
					List.of(new ApiResponse.FieldErrorDetail("status", "PENDING / APPROVED / REJECTED / ALL 중 하나")));
		}
	}

	private static String normalize(String keyword) {
		return StringUtils.hasText(keyword) ? keyword.trim() : null;
	}
}
