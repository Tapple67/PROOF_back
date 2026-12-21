package com.proof.user.activity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.proof.global.security.LoginUser;
import com.proof.user.activity.fake.controller.AuthController;
import com.proof.user.activity.fake.controller.BookmarkController;
import com.proof.user.entity.UserRole;

class ActivityLogAspectTest {

	private final ActivityLogWriter writer = mock(ActivityLogWriter.class);

	@SuppressWarnings("unchecked")
	private <T> T proxy(T target) {
		AspectJProxyFactory factory = new AspectJProxyFactory(target);
		factory.setProxyTargetClass(true);
		factory.addAspect(new ActivityLogAspect(writer));
		return (T) factory.getProxy();
	}

	private static void loginAs(long userId, UserRole role) {
		LoginUser me = new LoginUser(userId, role, role == UserRole.COMPANY ? 1L : null);
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(me, null, List.of()));
	}

	@AfterEach
	void clear() {
		SecurityContextHolder.clearContext();
	}

	@Test
	@DisplayName("개인 회원이 관심 공고를 담으면 행동 · 공고 번호를 남긴다")
	void personal() {
		loginAs(7, UserRole.PERSONAL);
		assertThat(proxy(new BookmarkController()).save(42L)).isEqualTo("ok");
		verify(writer).write(7L, ActivityType.BOOKMARK_ADD, 42L);
	}

	@Test
	@DisplayName("기업 회원 · 관리자 · 로그인 안 한 요청은 남기지 않는다")
	void notPersonal() {
		BookmarkController controller = proxy(new BookmarkController());
		loginAs(3001, UserRole.COMPANY);
		controller.save(1L);
		loginAs(6001, UserRole.ADMIN);
		controller.save(1L);
		SecurityContextHolder.clearContext();
		controller.save(1L);
		verify(writer, never()).write(anyLong(), any(), any());
	}

	@Test
	@DisplayName("예외로 끝났거나 실패 상태(4xx)로 응답한 요청은 남기지 않는다")
	void failed() {
		loginAs(7, UserRole.PERSONAL);
		BookmarkController controller = proxy(new BookmarkController());
		assertThatThrownBy(() -> controller.remove(1L)).isInstanceOf(IllegalStateException.class);
		controller.list();
		verify(writer, never()).write(anyLong(), any(), any());
	}

	@Test
	@DisplayName("표에 없는 메서드는 남기지 않는다")
	void notMapped() {
		loginAs(7, UserRole.PERSONAL);
		proxy(new BookmarkController()).notMapped(1L);
		verify(writer, never()).write(anyLong(), any(), any());
	}

	@Test
	@DisplayName("로그인은 아직 인증 정보가 없어서 응답에 담긴 개인 회원 번호로 남긴다 (기업 로그인은 제외)")
	void login() {
		AuthController controller = proxy(new AuthController());
		controller.login(9L, UserRole.PERSONAL);
		controller.login(3001L, UserRole.COMPANY);
		verify(writer).write(9L, ActivityType.LOGIN, null);
		verify(writer, never()).write(3001L, ActivityType.LOGIN, null);
	}

	@Test
	@DisplayName("로그를 남기다 오류가 나도 요청은 정상으로 끝난다")
	void writerFails() {
		loginAs(7, UserRole.PERSONAL);
		willThrow(new IllegalStateException("저장 실패")).given(writer).write(anyLong(), any(), any());
		assertThat(proxy(new BookmarkController()).save(42L)).isEqualTo("ok");
	}

	@Test
	@DisplayName("대상 번호는 postingId · postingId1 · documentId · id 이름의 숫자 인자에서 찾는다")
	void targetId() {
		assertThat(ActivityLogAspect.targetId(new String[] {"me", "postingId1"}, new Object[] {null, 5L})).isEqualTo(5L);
		assertThat(ActivityLogAspect.targetId(new String[] {"documentId", "versionId"}, new Object[] {3L, 9L})).isEqualTo(3L);
		assertThat(ActivityLogAspect.targetId(new String[] {"id"}, new Object[] {11L})).isEqualTo(11L);
		assertThat(ActivityLogAspect.targetId(new String[] {"page"}, new Object[] {2})).isNull();
		assertThat(ActivityLogAspect.targetId(null, new Object[0])).isNull();
	}
}
