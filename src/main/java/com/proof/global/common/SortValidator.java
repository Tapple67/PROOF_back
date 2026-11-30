package com.proof.global.common;

import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * 목록 API의 sort 쿼리 검사 — 허용한 필드만 정렬한다.
 * <p>@Query에 정렬을 붙이면 없는 필드가 Hibernate 예외(500)로 나오므로, 쿼리 전에 400 VALIDATION_FAILED로 막는다.
 */
public final class SortValidator {

	private SortValidator() {
	}

	public static void requireSortable(Pageable pageable, Set<String> allowed) {
		for (Sort.Order order : pageable.getSort()) {
			if (!allowed.contains(order.getProperty())) {
				throw new ProofException(ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.getMessage(),
						List.of(new ApiResponse.FieldErrorDetail("sort",
								"정렬할 수 없는 필드입니다: " + order.getProperty() + " (가능: " + String.join(", ", allowed) + ")")));
			}
		}
	}
}
