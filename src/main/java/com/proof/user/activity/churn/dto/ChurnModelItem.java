package com.proof.user.activity.churn.dto;

import tools.jackson.databind.JsonNode;

/**
 * 이탈 모델 하나 (관리자)
 *
 * @param version   모델 번호
 * @param status    PENDING 확인 대기 · ACTIVE 쓰는 중 · RETIRED 물러남 · REJECTED 거절 · SUPERSEDED 더 새 모델이 나옴
 * @param ownShare  우리 서비스 로그의 비중 0~1 (나머지는 처음에 쓴 더미)
 * @param metrics   겨룬 결과: auc(새 모델) · now_auc(그때 쓰던 모델) · why (첫 모델이면 null)
 * @param createdAt 만든 시각 (yyyy-MM-dd HH:mm)
 * @param decidedAt 켜거나 거절한 시각 (없으면 null)
 */
public record ChurnModelItem(int version, String status, double ownShare, JsonNode metrics, String createdAt,
		String decidedAt) {
}
