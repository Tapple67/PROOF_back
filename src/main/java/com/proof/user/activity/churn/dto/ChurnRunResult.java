package com.proof.user.activity.churn.dto;

import java.time.LocalDate;

/**
 * 이탈 채점 한 번 실행한 결과
 *
 * @param scoredOn      채점한 날 (한국 날짜)
 * @param modelVersion  모델 버전
 * @param scored        채점한 회원 수 (최근 7일 안에 활동한 개인 회원)
 * @param risky         위험 상위(기본 10%) 회원 수
 * @param pushed        이번에 푸시를 보낸 회원 수
 * @param alreadyPushed 최근 5일 안에 이미 받아 건너뛴 회원 수
 * @param held          푸시 효과를 재려고 일부러 보내지 않은 회원 수
 * @param noToken       기기 토큰이 없어 건너뛴 회원 수
 * @param sent          실제로 전송된 기기 수
 */
public record ChurnRunResult(LocalDate scoredOn, String modelVersion, int scored, int risky, int pushed,
		int alreadyPushed, int held, int noToken, int sent) {
}
