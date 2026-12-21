package com.proof.user.activity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;

class ActivityTypeTest {

	/** 실제 컨트롤러 (간단한 이름 → 클래스) */
	private static Map<String, Class<?>> controllers() {
		ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
		scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
		return scanner.findCandidateComponents("com.proof").stream()
				.map(BeanDefinition::getBeanClassName)
				.filter(name -> name.contains(".controller."))
				.map(name -> ClassUtils.resolveClassName(name, ActivityTypeTest.class.getClassLoader()))
				.collect(Collectors.toMap(Class::getSimpleName, Function.identity()));
	}

	@Test
	@DisplayName("표에 적힌 \"클래스#메서드\"가 모두 실제 컨트롤러에 있다 (팀원이 이름을 바꾸면 여기서 깨진다)")
	void everyHandlerExists() {
		Map<String, Class<?>> controllers = controllers();
		assertThat(ActivityType.byHandler().keySet()).allSatisfy(handler -> {
			String[] parts = handler.split("#");
			Class<?> controller = controllers.get(parts[0]);
			assertThat(controller).as("컨트롤러 %s", parts[0]).isNotNull();
			assertThat(Arrays.stream(controller.getDeclaredMethods()).map(m -> m.getName()))
					.as("%s의 메서드", parts[0]).contains(parts[1]);
		});
	}

	@Test
	@DisplayName("행동 이름은 DB 칸(30자) 안에 들어간다")
	void namesFitColumn() {
		assertThat(ActivityType.values()).allSatisfy(type -> assertThat(type.name().length()).isLessThanOrEqualTo(30));
	}

	@Test
	@DisplayName("표에 없는 메서드는 기록하지 않는다")
	void unknownHandler() {
		assertThat(ActivityType.of("PostingController#delete")).isEmpty();
		assertThat(ActivityType.of("BookmarkController#save")).contains(ActivityType.BOOKMARK_ADD);
	}
}
