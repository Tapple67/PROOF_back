package com.proof.user.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.proof.global.common.ApiResponse;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.user.dto.UserResponse;
import com.proof.user.service.UserService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

	private final UserService userService;

	/**
	 * AUTH-07 내 정보 조회
	 * <p>TODO 보안 설정(Spring Security · JWT)이 들어오면 파라미터에 {@code @AuthenticationPrincipal}을 붙인다.
	 * 지금은 security 의존성이 없어 어노테이션을 쓸 수 없다.
	 */
	@GetMapping("/me")
	public ApiResponse<UserResponse> me(LoginUser me) {
		if (me == null || me.userId() == null) {
			throw new ProofException(ErrorCode.UNAUTHORIZED);
		}
		return ApiResponse.ok(userService.getMe(me.userId()));
	}
}
