package com.proof.global.common;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * 공통 페이지 응답 — { content, page, size, totalElements, totalPages }
 * <p>Spring Data의 Page를 그대로 JSON으로 내보내지 않고 이 형식으로 바꿔서 돌려준다.
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

	public static <T> PageResponse<T> from(Page<T> page) {
		return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
				page.getTotalElements(), page.getTotalPages());
	}
}
