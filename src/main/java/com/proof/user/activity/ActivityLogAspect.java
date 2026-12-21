package com.proof.user.activity;

import java.util.Set;

import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import com.proof.user.dto.LoginResponse;
import com.proof.user.entity.UserRole;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 회원 행동 로그 — 컨트롤러 메서드가 성공적으로 끝나면 ActivityType 표에 있는 행동인지 보고 남긴다.
 * <ul>
 *   <li>팀원 컨트롤러는 고치지 않는다 (어노테이션 없이 "클래스#메서드" 이름으로 잡음)</li>
 *   <li>개인 회원만 남긴다 (기업 · 관리자 제외). 예외로 끝난 요청은 남기지 않는다</li>
 *   <li>저장은 ActivityLogWriter가 다른 스레드에서 한다. 여기서 무슨 일이 생겨도 응답은 그대로 나간다</li>
 * </ul>
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class ActivityLogAspect {

	/** 대상 번호로 쓸 인자 이름 (팀원 코드에 postingId1 같은 이름도 있어서 앞부분으로 본다) */
	private static final Set<String> TARGET_PREFIXES = Set.of("postingId", "documentId");

	private final ActivityLogWriter writer;

	@AfterReturning(
			pointcut = "within(com.proof..controller..*)",
			returning = "result")
	public void record(JoinPoint joinPoint, Object result) {
		try {
			MethodSignature signature = (MethodSignature) joinPoint.getSignature();
			String handler = signature.getDeclaringType().getSimpleName() + "#" + signature.getName();
			ActivityType action = ActivityType.of(handler).orElse(null);
			if (action == null || !succeeded(result)) {
				return;
			}
			Long userId = action == ActivityType.LOGIN ? loggedInPersonal(result) : currentPersonal();
			if (userId != null) {
				writer.write(userId, action, targetId(signature.getParameterNames(), joinPoint.getArgs()));
			}
		} catch (RuntimeException e) {
			log.warn("행동 로그를 남기지 못했습니다: {}", joinPoint.getSignature().toShortString(), e);
		}
	}

	/** ResponseEntity로 실패 상태를 돌려준 경우는 남기지 않는다 */
	private static boolean succeeded(Object result) {
		return !(result instanceof ResponseEntity<?> response) || response.getStatusCode().is2xxSuccessful();
	}

	/** 지금 요청한 개인 회원 번호 (로그인 안 했거나 개인 회원이 아니면 null) */
	private static Long currentPersonal() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.getPrincipal() instanceof LoginUser me && me.role() == UserRole.PERSONAL) {
			return me.userId();
		}
		return null;
	}

	/** 로그인 응답에서 방금 로그인한 개인 회원 번호 (로그인 요청 때는 아직 인증 정보가 없다) */
	private static Long loggedInPersonal(Object result) {
		Object body = result instanceof ResponseEntity<?> response ? response.getBody() : result;
		if (body instanceof ApiResponse<?> api && api.data() instanceof LoginResponse login
				&& login.user() != null && login.user().role() == UserRole.PERSONAL) {
			return login.user().userId();
		}
		return null;
	}

	/** 인자 중 postingId · documentId · id 이름의 숫자 */
	static Long targetId(String[] names, Object[] args) {
		if (names == null) {
			return null;
		}
		for (int i = 0; i < names.length && i < args.length; i++) {
			String name = names[i];
			boolean target = "id".equals(name) || TARGET_PREFIXES.stream().anyMatch(name::startsWith);
			if (target && args[i] instanceof Number number) {
				return number.longValue();
			}
		}
		return null;
	}
}
