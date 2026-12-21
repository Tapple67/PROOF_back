package com.proof.notification.push;

import java.util.List;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;

/**
 * Firebase 키가 없을 때 — 보내지 않고 로그만 남긴다 (로컬 개발 · 테스트)
 * <p>보낸 것으로 친다 → 마감 알림 기록(bookmarks.deadline_notified_at)도 남는다.
 */
@Slf4j
public class LoggingFcmSender implements FcmSender {

	@Override
	public SendResult send(List<String> tokens, String title, String body, Map<String, String> data) {
		log.info("[푸시 · 키 없음, 보내지 않음] 기기 {}대 · {} · {} · {}", tokens.size(), title, body, data);
		return new SendResult(tokens.size(), List.of());
	}
}
