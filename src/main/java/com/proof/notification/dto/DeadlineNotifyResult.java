package com.proof.notification.dto;

/**
 * 마감 알림 한 번 실행한 결과
 *
 * @param targets       알림 대상 관심 공고 수
 * @param notified      알림을 보낸(기록한) 관심 공고 수
 * @param noToken       회원에게 기기 토큰이 없어 건너뛴 수 (기록하지 않음 → 토큰이 생기면 다음에 보냄)
 * @param sent          실제로 전송된 기기 수
 * @param removedTokens 쓸 수 없어 지운 토큰 수
 */
public record DeadlineNotifyResult(int targets, int notified, int noToken, int sent, int removedTokens) {

	public static final DeadlineNotifyResult EMPTY = new DeadlineNotifyResult(0, 0, 0, 0, 0);
}
