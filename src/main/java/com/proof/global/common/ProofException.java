package com.proof.global.common;

import java.util.List;

/**
 * 비즈니스 예외 — GlobalExceptionHandler가 ErrorCode의 HTTP 상태와 공통 응답 형식으로 바꾼다.
 */
public class ProofException extends RuntimeException {

	private final ErrorCode errorCode;
	private final List<ApiResponse.FieldErrorDetail> details;

	public ProofException(ErrorCode errorCode) {
		this(errorCode, errorCode.getMessage(), List.of());
	}

	public ProofException(ErrorCode errorCode, String message) {
		this(errorCode, message, List.of());
	}

	public ProofException(ErrorCode errorCode, String message, List<ApiResponse.FieldErrorDetail> details) {
		super(message);
		this.errorCode = errorCode;
		this.details = details;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

	public List<ApiResponse.FieldErrorDetail> getDetails() {
		return details;
	}
}
