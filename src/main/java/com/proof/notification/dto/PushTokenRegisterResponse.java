package com.proof.notification.dto;

/**
 * 기기 토큰 등록 결과
 *
 * @param created 새로 만들었으면 true (201), 이미 있던 토큰을 갱신했으면 false (200)
 */
public record PushTokenRegisterResponse(Long pushTokenId, boolean created) {
}
