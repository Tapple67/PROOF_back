package com.proof.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.proof.global.security.CompanyApprovalInterceptor;

import lombok.RequiredArgsConstructor;

/**
 * Spring MVC 설정 — 인터셉터를 어느 주소에 적용할지 등록한다.
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

	private final CompanyApprovalInterceptor companyApprovalInterceptor;

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		// 승인 전 기업 차단 — 기업 API는 회사가 승인(APPROVED)된 담당자만
		registry.addInterceptor(companyApprovalInterceptor)
				.addPathPatterns("/api/v1/company/**");
	}
}
