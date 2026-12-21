package com.proof.notification.push;

import java.util.List;
import java.util.Map;

/**
 * 휴대폰 푸시 보내기 — FCM(Firebase Cloud Messaging)
 * <p>키가 있으면 {@link FirebaseFcmSender}(실제 전송), 없으면 {@link LoggingFcmSender}(로그만)가 쓰인다.
 * 어느 쪽을 쓸지는 {@link com.proof.notification.config.NotificationConfig}가 정한다.
 */
public interface FcmSender {

	/**
	 * 같은 알림을 여러 기기에 보낸다
	 *
	 * @param tokens 기기 토큰 (push_tokens.token)
	 * @param data   알림을 눌렀을 때 앱이 읽는 값 (예: postingId)
	 * @return 보낸 수 · 더는 쓸 수 없는 토큰(앱 삭제 등 — 호출한 쪽이 push_tokens에서 지운다)
	 */
	SendResult send(List<String> tokens, String title, String body, Map<String, String> data);

	record SendResult(int successCount, List<String> invalidTokens) {
	}
}
