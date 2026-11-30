package com.proof.global.common;

import java.util.List;

/**
 * 공통 응답 형식 — { success, data, error { code, message, details } }
 */
public record ApiResponse<T>(boolean success, T data, ErrorBody error) {

	public static <T> ApiResponse<T> ok(T data) {
		return new ApiResponse<>(true, data, null);
	}

	public static ApiResponse<Void> fail(ErrorCode code, String message, List<FieldErrorDetail> details) {
		return new ApiResponse<>(false, null,
				new ErrorBody(code.name(), message, details == null ? List.of() : details));
	}

	public static ApiResponse<Void> fail(ErrorCode code) {
		return fail(code, code.getMessage(), List.of());
	}

	/** 오류 내용 */
	public record ErrorBody(String code, String message, List<FieldErrorDetail> details) {
	}

	/** 필드별 검증 실패 사유 (예: { "field": "email", "reason": "이메일 형식이 아닙니다" }) */
	public record FieldErrorDetail(String field, String reason) {
	}
}
