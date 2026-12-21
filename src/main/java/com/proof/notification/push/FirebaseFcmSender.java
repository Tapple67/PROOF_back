package com.proof.notification.push;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Firebase Admin SDK로 실제 전송
 * <p>FCM은 한 번에 최대 500대까지 보낼 수 있어 500개씩 나눠 보낸다.
 */
@Slf4j
@RequiredArgsConstructor
public class FirebaseFcmSender implements FcmSender {

	/** FCM multicast 한 번에 보낼 수 있는 토큰 수 */
	static final int MAX_TOKENS = 500;

	/** 이 오류면 토큰을 더 쓸 수 없다 (앱 삭제 · 다른 Firebase 프로젝트 토큰 · 잘못된 토큰) */
	private static final Set<MessagingErrorCode> INVALID_TOKEN_ERRORS = Set.of(
			MessagingErrorCode.UNREGISTERED, MessagingErrorCode.SENDER_ID_MISMATCH,
			MessagingErrorCode.INVALID_ARGUMENT);

	private final FirebaseMessaging messaging;

	@Override
	public SendResult send(List<String> tokens, String title, String body, Map<String, String> data) {
		int success = 0;
		List<String> invalid = new ArrayList<>();
		for (int from = 0; from < tokens.size(); from += MAX_TOKENS) {
			List<String> chunk = tokens.subList(from, Math.min(from + MAX_TOKENS, tokens.size()));
			MulticastMessage message = MulticastMessage.builder()
					.addAllTokens(chunk)
					.setNotification(Notification.builder().setTitle(title).setBody(body).build())
					.putAllData(data)
					// 앱이 꺼져 있거나 절전 중이어도 바로 뜨게
					.setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
					.build();
			try {
				BatchResponse response = messaging.sendEachForMulticast(message);
				success += response.getSuccessCount();
				List<SendResponse> responses = response.getResponses();
				for (int i = 0; i < responses.size(); i++) {
					FirebaseMessagingException e = responses.get(i).getException();
					if (e == null) {
						continue;
					}
					if (INVALID_TOKEN_ERRORS.contains(e.getMessagingErrorCode())) {
						invalid.add(chunk.get(i));
					} else {
						log.warn("[푸시] 한 기기 전송 실패 ({}): {}", e.getMessagingErrorCode(), e.getMessage());
					}
				}
			} catch (FirebaseMessagingException e) {
				// 묶음 전체 실패 (인증 · 네트워크) — 이번 묶음은 못 보낸 것으로 두고 다음 실행에 다시 보낸다
				log.error("[푸시] 전송 실패 ({}): {}", e.getMessagingErrorCode(), e.getMessage());
			}
		}
		return new SendResult(success, invalid);
	}
}
