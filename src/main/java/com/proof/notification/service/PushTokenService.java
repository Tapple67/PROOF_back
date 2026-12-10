package com.proof.notification.service;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.notification.dto.PushTokenRegisterRequest;
import com.proof.notification.dto.PushTokenRegisterResponse;
import com.proof.notification.entity.PushToken;
import com.proof.notification.repository.PushTokenRepository;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PushTokenService {

	private final PushTokenRepository pushTokenRepository;
	private final UserRepository userRepository;

	/**
	 * 기기 토큰 등록 · 갱신 — 같은 토큰이 있으면 새로 만들지 않고 회원 · 기기 종류 · 갱신 시각만 바꾼다
	 * <p>개인 회원만 (보안 설정에서 검사). 한 기기에서 다른 계정으로 로그인하면 토큰이 새 계정으로 옮겨진다.
	 */
	@Transactional
	public PushTokenRegisterResponse register(Long userId, PushTokenRegisterRequest request) {
		String token = request.token().trim();
		// 회원은 ID만 알면 되므로 SELECT 없이 참조만 만든다
		User user = userRepository.getReferenceById(userId);

		// 1. 이미 있는 토큰이면 갱신 (변경 감지로 UPDATE)
		Optional<PushToken> found = pushTokenRepository.findByToken(token);
		if (found.isPresent()) {
			PushToken pushToken = found.get();
			pushToken.refresh(user, request.platform());
			return new PushTokenRegisterResponse(pushToken.getId(), false);
		}

		// 2. 없으면 새로 — saveAndFlush로 바로 써서, 같은 토큰이 동시에 들어와 UNIQUE에 걸리면 여기서 잡는다
		try {
			PushToken saved = pushTokenRepository.saveAndFlush(PushToken.create(user, token, request.platform()));
			return new PushTokenRegisterResponse(saved.getId(), true);
		} catch (DataIntegrityViolationException e) {
			throw new ProofException(ErrorCode.CONFLICT);
		}
	}

	/**
	 * 기기 토큰 삭제 — 앱 로그아웃 · 알림 끄기
	 * <p>없는 토큰이면 이미 지워진 것으로 보고 그냥 끝낸다(204). 다른 회원의 토큰이면 403.
	 */
	@Transactional
	public void delete(Long userId, String token) {
		pushTokenRepository.findByToken(token.trim()).ifPresent(pushToken -> {
			if (!pushToken.isOwnedBy(userId)) {
				throw new ProofException(ErrorCode.FORBIDDEN);
			}
			pushTokenRepository.delete(pushToken);
		});
	}
}
