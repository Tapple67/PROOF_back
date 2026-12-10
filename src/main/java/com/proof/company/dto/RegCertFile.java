package com.proof.company.dto;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;

/**
 * 사업자등록증 파일 — Service → Controller 전달용 (파일 내용 · 종류 · 내려받을 때 이름)
 */
public record RegCertFile(Resource resource, MediaType mediaType, String fileName) {
}
