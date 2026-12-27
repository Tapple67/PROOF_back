package com.proof.global.common;

import org.springframework.http.HttpStatus;

/**
 * 공통 오류 코드 — API 명세서 공통 오류 표 기준
 * <p>기능별 코드(ALREADY_REVIEWED, DUPLICATE_REPORT 등)는 담당 API를 만들 때 여기에 추가한다.
 */
public enum ErrorCode {

	VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "정보가 올바르지 않습니다."),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
	TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 토큰을 재발급해 주세요."),
	INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "유효하지 않은 토큰입니다."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "대상을 찾을 수 없습니다."),
	CONFLICT(HttpStatus.CONFLICT, "요청이 현재 상태와 충돌합니다."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 오류가 발생했습니다."),

	// 회원가입
	INVALID_PASSWORD(HttpStatus.BAD_REQUEST, "비밀번호는 8~64자이며 영문 · 숫자 · 특수문자를 모두 포함해야 합니다."),
	EMAIL_DUPLICATED(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
	EMAIL_NOT_VERIFIED(HttpStatus.BAD_REQUEST, "이메일 인증을 먼저 완료해 주세요."),

	// 이메일 인증번호
	INVALID_VERIFICATION_CODE(HttpStatus.BAD_REQUEST, "인증번호가 올바르지 않거나 만료되었습니다."),
	VERIFICATION_TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "인증번호를 너무 자주 요청했습니다. 잠시 후 다시 시도해 주세요."),
	MAIL_SEND_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "인증 메일을 보내지 못했습니다. 잠시 후 다시 시도해 주세요."),

	// 로그인
	INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
	LOGIN_LOCKED(HttpStatus.TOO_MANY_REQUESTS, "로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요."),

	// 소셜 로그인
	SOCIAL_LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "소셜 로그인에 실패했습니다. 다시 시도해 주세요."),
	SOCIAL_EMAIL_REQUIRED(HttpStatus.BAD_REQUEST, "확인된 이메일이 없어 가입할 수 없습니다. 이메일 제공에 동의했는지 확인해 주세요."),

	// 토큰 재발급
	REFRESH_EXPIRED(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),

	// 기업 회원가입
	BUSINESS_REG_NO_DUPLICATED(HttpStatus.CONFLICT, "이미 등록된 사업자등록번호입니다."),
	BUSINESS_NOT_VERIFIED(HttpStatus.BAD_REQUEST, "국세청 기록과 일치하지 않습니다. 사업자등록번호 · 대표자명 · 개업일자를 확인해 주세요."),
	INVALID_FILE_TYPE(HttpStatus.BAD_REQUEST, "사업자등록증은 PDF · JPG · PNG 파일만 올릴 수 있습니다."),
	FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "파일은 10MB 이하만 올릴 수 있습니다."),

	// 기업 승인·반려
	REVIEW_NOTE_REQUIRED(HttpStatus.BAD_REQUEST, "반려할 때는 사유를 입력해야 합니다."),
	ALREADY_REVIEWED(HttpStatus.CONFLICT, "이미 승인 또는 반려된 신청입니다."),

	// 승인 전 기업 차단
	COMPANY_NOT_APPROVED(HttpStatus.FORBIDDEN, "기업 승인 후 이용할 수 있습니다."),

	// 신고
	TARGET_NOT_FOUND(HttpStatus.NOT_FOUND, "신고할 대상을 찾을 수 없습니다."),
	DUPLICATE_REPORT(HttpStatus.CONFLICT, "이미 접수된 신고가 처리 중입니다."),
	HANDLE_NOTE_REQUIRED(HttpStatus.BAD_REQUEST, "처리 완료할 때는 처리 내용을 입력해야 합니다."),
	INVALID_HIDE_TARGET(HttpStatus.BAD_REQUEST, "공고 신고만 공고를 비공개로 돌릴 수 있습니다."),
	ALREADY_HANDLED(HttpStatus.CONFLICT, "이미 처리 완료된 신고입니다."),

	// 모의 면접 음성
	VOICE_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "음성을 처리하지 못했어요. 잠시 뒤 다시 시도해 주세요.");

	private final HttpStatus status;
	private final String message;

	ErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getMessage() {
		return message;
	}
}
