package com.proof.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/** 인증 메일 모양 — 실제로 보내지 않고 만든 메일만 확인 */
class VerificationMailSenderTest {

	@SuppressWarnings("unchecked")
	private static ObjectProvider<JavaMailSender> providerOf(JavaMailSender sender) {
		ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
		when(provider.getIfAvailable()).thenReturn(sender);
		return provider;
	}

	@Test
	@DisplayName("HTML · 글자 본문에 번호가 들어가고, 사진이 본문용(cid:raccoon)으로 붙는다")
	void buildsHtmlMailWithImage() throws Exception {
		JavaMailSender javaMail = mock(JavaMailSender.class);
		when(javaMail.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
		VerificationMailSender sender = new VerificationMailSender(providerOf(javaMail), "smtp.gmail.com", "proof@gmail.com");

		sender.send("new@example.com", "123456");

		ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
		verify(javaMail).send(sent.capture());
		MimeMessage message = sent.getValue();
		assertThat(message.getSubject()).isEqualTo(VerificationMailSender.SUBJECT);
		assertThat(message.getAllRecipients()[0].toString()).isEqualTo("new@example.com");

		message.saveChanges();
		ByteArrayOutputStream raw = new ByteArrayOutputStream();
		message.writeTo(raw);
		String mime = raw.toString(StandardCharsets.UTF_8);
		assertThat(mime).contains("Content-ID: <raccoon>", "image/jpeg", "text/html", "text/plain");
	}

	@Test
	@DisplayName("양식의 {{code}}가 번호로 바뀌고 사진 자리가 있다")
	void template() {
		VerificationMailSender sender = new VerificationMailSender(null, "", "");
		String html = sender.html("654321");
		assertThat(html).contains("654321", "cid:raccoon").doesNotContain("{{code}}");
		assertThat(VerificationMailSender.plainText("654321")).contains("654321");
	}

	@Test
	@DisplayName("메일 설정이 없으면 보내지 않는다 (로그에만)")
	void noHostNoSend() {
		JavaMailSender javaMail = mock(JavaMailSender.class);
		new VerificationMailSender(providerOf(javaMail), "", "").send("new@example.com", "123456");
		verify(javaMail, never()).send(any(MimeMessage.class));
	}
}
