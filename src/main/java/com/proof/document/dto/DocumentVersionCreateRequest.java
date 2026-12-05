package com.proof.document.dto;

import jakarta.validation.constraints.NotNull;
import org.springframework.web.multipart.MultipartFile;

/** 기존 이력서·포트폴리오의 새 PDF 버전 업로드 요청. */
public record DocumentVersionCreateRequest(@NotNull MultipartFile file) {
}
