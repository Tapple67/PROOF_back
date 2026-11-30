package com.proof.user.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
	 * <p>로그인 정보는 JwtAuthenticationFilter가 넣은 LoginUser. 로그인하지 않았으면 보안 설정에서 먼저 401이 나간다.
	 */
	@GetMapping("/me")
	public ApiResponse<UserResponse> me(@AuthenticationPrincipal LoginUser me) {
		if (me == null || me.userId() == null) {
			throw new ProofException(ErrorCode.UNAUTHORIZED);
		}
		return ApiResponse.ok(userService.getMe(me.userId()));
	}
}
