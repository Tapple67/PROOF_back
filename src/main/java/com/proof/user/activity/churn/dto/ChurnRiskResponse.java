package com.proof.user.activity.churn.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 위험 회원 목록 (관리자)
 *
 * @param scoredOn 채점한 날 (채점 기록이 없으면 null)
 * @param users    위험 순위 높은 순
 */
public record ChurnRiskResponse(LocalDate scoredOn, List<Item> users) {

	/**
	 * @param userId   회원 번호
	 * @param name     이름 (탈퇴했으면 null)
	 * @param score    이탈 위험 점수 0~1 (순서용, 확률 아님)
	 * @param riskRank 그날 위험 순위 0~1 (1이 가장 위험)
	 * @param reasons  점수를 올린 이유 (최대 2개)
	 * @param pushedAt 그날 이탈 방지 푸시를 보낸 시각 (yyyy-MM-dd HH:mm, 안 보냈으면 null)
	 * @param held     푸시 효과를 재려고 일부러 보내지 않았는지
	 */
	public record Item(Long userId, String name, double score, double riskRank, List<String> reasons,
			String pushedAt, boolean held) {
	}
}
