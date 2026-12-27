package com.proof.global.common;

import java.util.List;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * 모든 예외를 공통 응답 형식(ApiResponse)으로 바꾼다.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	/** 서비스에서 던진 비즈니스 예외 */
	@ExceptionHandler(ProofException.class)
	public ResponseEntity<ApiResponse<Void>> handleProof(ProofException e) {
		ErrorCode code = e.getErrorCode();
		return ResponseEntity.status(code.getStatus())
				.body(ApiResponse.fail(code, e.getMessage(), e.getDetails()));
	}

	/** @Valid @RequestBody 검증 실패 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiResponse<Void>> handleBodyValidation(MethodArgumentNotValidException e) {
		List<ApiResponse.FieldErrorDetail> details = e.getBindingResult().getFieldErrors().stream()
				.map(f -> new ApiResponse.FieldErrorDetail(f.getField(), f.getDefaultMessage()))
				.toList();
		return validationFailed(details);
	}

	/** @RequestParam · @PathVariable 제약(@Min 등) 검증 실패 */
	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<ApiResponse<Void>> handleMethodValidation(HandlerMethodValidationException e) {
		List<ApiResponse.FieldErrorDetail> details = e.getParameterValidationResults().stream()
				.flatMap(r -> r.getResolvableErrors().stream()
						.map(err -> new ApiResponse.FieldErrorDetail(
								r.getMethodParameter().getParameterName(), err.getDefaultMessage())))
				.toList();
		return validationFailed(details);
	}

	/** 쿼리 값 형식 오류 (예: status=WRONG) */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
		return validationFailed(List.of(
				new ApiResponse.FieldErrorDetail(e.getName(), "허용되지 않는 값입니다: " + e.getValue())));
	}

	/** 필수 쿼리 값 누락 */
	@ExceptionHandler(MissingServletRequestParameterException.class)
	public ResponseEntity<ApiResponse<Void>> handleMissingParam(MissingServletRequestParameterException e) {
		return validationFailed(List.of(new ApiResponse.FieldErrorDetail(e.getParameterName(), "필수 값입니다")));
	}

	/** JSON 본문을 읽을 수 없음 (형식 오류 · enum 값 오류) */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiResponse<Void>> handleNotReadable(HttpMessageNotReadableException e) {
		return ResponseEntity.badRequest()
				.body(ApiResponse.fail(ErrorCode.VALIDATION_FAILED, "요청 본문을 읽을 수 없습니다.", List.of()));
	}

	/** 정렬 필드 오류 (예: sort=wrongField,asc) */
	@ExceptionHandler(PropertyReferenceException.class)
	public ResponseEntity<ApiResponse<Void>> handlePropertyReference(PropertyReferenceException e) {
		return validationFailed(List.of(
				new ApiResponse.FieldErrorDetail("sort", "정렬할 수 없는 필드입니다: " + e.getPropertyName())));
	}

	/** 없는 경로 */
	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ApiResponse<Void>> handleNoResource(NoResourceFoundException e) {
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.fail(ErrorCode.NOT_FOUND));
	}

	/** 지원하지 않는 HTTP 메서드 */
	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
		return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
				.body(ApiResponse.fail(ErrorCode.VALIDATION_FAILED, "지원하지 않는 요청 방식입니다.", List.of()));
	}

	/** 지원하지 않는 Content-Type (예: multipart로 받는 곳에 JSON을 보냄) */
	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException e) {
		return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
				.body(ApiResponse.fail(ErrorCode.VALIDATION_FAILED, "지원하지 않는 요청 형식입니다.", List.of()));
	}

	/** 업로드 파일이 spring.servlet.multipart.max-file-size(10MB)를 넘음 — Controller에 오기 전에 난다 */
	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e) {
		return ResponseEntity.status(ErrorCode.FILE_TOO_LARGE.getStatus())
				.body(ApiResponse.fail(ErrorCode.FILE_TOO_LARGE));
	}

	/** @PreAuthorize로 막은 요청 (예: 기업 계정으로 개인 회원 API 호출) */
	@ExceptionHandler(AccessDeniedException.class)
	public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException e) {
		return ResponseEntity.status(ErrorCode.FORBIDDEN.getStatus())
				.body(ApiResponse.fail(ErrorCode.FORBIDDEN));
	}

	/** 응답을 보내는 중에 사용자가 화면을 닫음 (예: 면접 실시간 연결) — 받을 곳이 없으므로 아무것도 보내지 않는다 */
	@ExceptionHandler(AsyncRequestNotUsableException.class)
	public void handleDisconnected(AsyncRequestNotUsableException e, HttpServletResponse response) {
		log.debug("응답을 받기 전에 연결이 끊김: {}", e.getMessage());
	}

	/** 그 밖의 오류 — 내용은 로그에만 남기고 응답에는 넣지 않는다 */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResponse<Void>> handleUnknown(Exception e) {
		log.error("처리하지 못한 예외", e);
		return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
				.body(ApiResponse.fail(ErrorCode.INTERNAL_ERROR));
	}

	private ResponseEntity<ApiResponse<Void>> validationFailed(List<ApiResponse.FieldErrorDetail> details) {
		return ResponseEntity.badRequest().body(ApiResponse.fail(
				ErrorCode.VALIDATION_FAILED, ErrorCode.VALIDATION_FAILED.getMessage(), details));
	}
}
