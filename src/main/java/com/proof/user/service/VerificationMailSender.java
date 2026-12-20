package com.proof.user.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.proof.user.config.MailAsyncConfig;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;

/**
 * 인증번호 메일 보내기 — HTML 본문(resources/mail/verification.html) + 사진을 본문에 붙여 보낸다.
 * <p>HTML을 못 보는 메일 앱을 위해 글자 본문도 같이 넣는다.
 * <p>메일 서버 설정(MAIL_HOST)이 없으면 보내지 않고 서버 로그에 번호를 남긴다 — 로컬 개발에서 메일 없이 가입해 볼 수 있게.
 * 배포 서버는 반드시 MAIL_HOST · MAIL_USERNAME · MAIL_PASSWORD를 넣는다.
 */
@Slf4j
@Component
public class VerificationMailSender {

	static final String SUBJECT = "[프루프] 이메일 인증번호";
	static final String IMAGE_ID = "raccoon";
	private static final ClassPathResource TEMPLATE = new ClassPathResource("mail/verification.html");
	private static final ClassPathResource IMAGE = new ClassPathResource("mail/raccoon.jpg");

	private final ObjectProvider<JavaMailSender> javaMailSender;
	private final String host;
	private final String from;
	private final String htmlTemplate;

	public VerificationMailSender(ObjectProvider<JavaMailSender> javaMailSender,
			@Value("${spring.mail.host:}") String host,
			@Value("${spring.mail.username:}") String from) {
		this.javaMailSender = javaMailSender;
		this.host = host;
		this.from = from;
		this.htmlTemplate = readTemplate();
	}

	/**
	 * 메일 전용 스레드에서 보낸다. 부른 쪽은 기다리지 않는다.
	 * <p>실패하면(메일 서버 거절 · 연결 안 됨) 돌려준 결과가 MailException으로 끝난다.
	 */
	@Async(MailAsyncConfig.MAIL_EXECUTOR)
	public CompletableFuture<Void> send(String email, String code) {
		JavaMailSender sender = javaMailSender == null ? null : javaMailSender.getIfAvailable();
		if (!StringUtils.hasText(host) || sender == null) {
			log.warn("메일 설정이 없어 인증번호를 보내지 않고 로그에만 남깁니다: {} → {}", email, code);
			return CompletableFuture.completedFuture(null);
		}

		MimeMessage message = sender.createMimeMessage();
		try {
			// multipart = true: 글자 본문 · HTML 본문 · 본문 속 사진을 한 메일에
			MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
			helper.setFrom(from);
			helper.setTo(email);
			helper.setSubject(SUBJECT);
			helper.setText(plainText(code), html(code));
			helper.addInline(IMAGE_ID, IMAGE, "image/jpeg"); // HTML의 <img src="cid:raccoon">
		} catch (MessagingException e) {
			throw new MailPreparationException("인증 메일을 만들지 못했습니다.", e);
		}

		try {
			sender.send(message);
		} catch (MailException e) {
			log.warn("인증 메일 보내기 실패: {} ({})", email, e.getMessage());
			throw e;
		}
		return CompletableFuture.completedFuture(null);
	}

	/** HTML 양식의 {{code}}에 번호를 넣는다 */
	String html(String code) {
		return htmlTemplate.replace("{{code}}", code);
	}

	/** HTML을 못 보는 메일 앱용 */
	static String plainText(String code) {
		return """
				프루프 회원가입 인증번호입니다.

				%s

				10분 안에 가입 화면에 입력해 주세요.
				직접 요청하지 않았다면 이 메일은 무시해도 됩니다.
				""".formatted(code);
	}

	private static String readTemplate() {
		try {
			return TEMPLATE.getContentAsString(StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException("메일 양식(mail/verification.html)을 읽지 못했습니다.", e);
		}
	}
}
