package com.proof.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.user.dto.UserResponse;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

	private final UserRepository userRepository;

	/** AUTH-07 내 정보 조회 — 기업 담당자는 소속 기업의 승인 상태 · 반려 사유도 함께 */
	public UserResponse getMe(Long userId) {
		return userRepository.findWithCompanyById(userId)
				.map(UserResponse::from)
				.orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND, "회원을 찾을 수 없습니다."));
	}
}
