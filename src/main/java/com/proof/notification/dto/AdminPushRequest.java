package com.proof.notification.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 관리자 푸시 보내기 요청
 *
 * @param target  받는 사람: ALL(앱 기기를 등록한 모든 회원) · CHURN_RISK(가장 최근 채점의 이탈 위험 상위 회원) · USERS(아래 회원만)
 * @param userIds USERS일 때 회원 번호 (emails와 같이 써도 됨)
 * @param emails  USERS일 때 회원 이메일
 * @param title   알림 제목 (50자)
 * @param body    알림 본문 (200자)
 */
public record AdminPushRequest(
		@NotNull Target target,
		@Size(max = 500) List<Long> userIds,
		@Size(max = 500) List<String> emails,
		@NotBlank @Size(max = 50) String title,
		@NotBlank @Size(max = 200) String body) {

	public enum Target {
		ALL, CHURN_RISK, USERS
	}
}
