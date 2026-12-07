package com.proof.document.dto;

import com.proof.document.entity.DocType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

/** 이력서·포트폴리오 PDF 등록 요청 (multipart/form-data). */
public record DocumentCreateRequest(
		@NotBlank @Size(max = 200) String title,
		@NotNull DocType docType,
		@NotNull MultipartFile file) {

	@AssertTrue(message = "자료 종류는 RESUME 또는 PORTFOLIO여야 합니다.")
	public boolean isPdfDocumentType() {
		return docType == null || docType == DocType.RESUME || docType == DocType.PORTFOLIO;
	}
}
