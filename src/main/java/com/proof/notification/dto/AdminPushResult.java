package com.proof.notification.dto;

import java.util.List;

/**
 * 관리자 푸시 보내기 결과
 *
 * @param targetUsers   받는 사람으로 고른 회원 수
 * @param pushedUsers   한 대 이상 전송된 회원 수
 * @param noToken       앱 기기 토큰이 없어 못 보낸 회원 수
 * @param sent          실제로 전송된 기기 수
 * @param removedTokens 쓸 수 없어 지운 토큰 수
 * @param unknownEmails 찾지 못한 이메일 (USERS)
 */
public record AdminPushResult(int targetUsers, int pushedUsers, int noToken, int sent, int removedTokens,
		List<String> unknownEmails) {
}
