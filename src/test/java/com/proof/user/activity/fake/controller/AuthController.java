package com.proof.user.activity.fake.controller;

import org.springframework.http.ResponseEntity;

import com.proof.global.common.ApiResponse;
import com.proof.user.dto.LoginResponse;
import com.proof.user.dto.LoginResponse.LoginUserInfo;
import com.proof.user.entity.UserRole;

/** ActivityLogAspectTest용 (@RestController를 붙이면 전체 테스트에서 진짜 컨트롤러와 이름이 겹치므로 붙이지 않음)
 * 가짜 로그인 — 응답에 들어 있는 회원 번호로 남긴다 */
public class AuthController {

	public ResponseEntity<ApiResponse<LoginResponse>> login(Long userId, UserRole role) {
		LoginUserInfo user = new LoginUserInfo(userId, "테스트", role, null, null);
		return ResponseEntity.ok(ApiResponse.ok(new LoginResponse("token", 1800, user)));
	}
}
