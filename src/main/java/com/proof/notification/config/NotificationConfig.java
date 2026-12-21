package com.proof.notification.config;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.StringUtils;

import com.google.auth.oauth2.ServiceAccountCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.proof.notification.push.FcmSender;
import com.proof.notification.push.FirebaseFcmSender;
import com.proof.notification.push.LoggingFcmSender;

import lombok.extern.slf4j.Slf4j;

/**
 * 푸시 알림 설정
 * <p>- 스케줄 실행 켜기(@EnableScheduling) — 지금은 마감 알림 배치만 쓴다
 * <p>- FCM 전송기: fcm.credentials-path(서비스 계정 키 JSON 경로)가 있으면 실제 전송, 없거나 읽지 못하면 로그만.
 * 키가 없어도 서버는 정상으로 켜진다 (팀원 로컬 개발에 영향 없음).
 */
@Slf4j
@Configuration
@EnableScheduling
public class NotificationConfig {

	/** 다른 곳에서 FirebaseApp을 만들어도 겹치지 않게 이름을 붙인다 */
	private static final String FIREBASE_APP_NAME = "proof-push";

	@Bean
	FcmSender fcmSender(@Value("${fcm.credentials-path:}") String credentialsPath) {
		if (!StringUtils.hasText(credentialsPath)) {
			log.info("[푸시] fcm.credentials-path가 없어 알림을 보내지 않고 로그만 남깁니다");
			return new LoggingFcmSender();
		}
		try (InputStream in = Files.newInputStream(Path.of(credentialsPath))) {
			// 서비스 계정 키만 받는다 (다른 종류의 인증 파일은 거절)
			ServiceAccountCredentials credentials = ServiceAccountCredentials.fromStream(in);
			FirebaseOptions options = FirebaseOptions.builder().setCredentials(credentials).build();
			FirebaseApp app = FirebaseApp.getApps().stream()
					.filter(a -> a.getName().equals(FIREBASE_APP_NAME))
					.findFirst()
					.orElseGet(() -> FirebaseApp.initializeApp(options, FIREBASE_APP_NAME));
			log.info("[푸시] Firebase 키를 읽었습니다 — 실제로 보냅니다 (프로젝트 {})", credentials.getProjectId());
			return new FirebaseFcmSender(FirebaseMessaging.getInstance(app));
		} catch (Exception e) {
			// 키 파일이 없거나 깨졌어도 서버는 켠다 — 알림만 로그로 대신한다
			log.error("[푸시] Firebase 키를 읽지 못해 로그만 남깁니다 ({}): {}", credentialsPath, e.getMessage());
			return new LoggingFcmSender();
		}
	}
}
