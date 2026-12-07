package com.proof.document.dto;

import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import java.time.LocalDateTime;
import java.util.List;

public record DocumentDetailResponse(
		Long documentId, String title, DocType docType, LocalDateTime createdAt,
		List<DocumentVersionResponse> versions) {

	public static DocumentDetailResponse from(Document document, List<DocumentVersion> versions) {
		return new DocumentDetailResponse(document.getId(), document.getTitle(), document.getDocType(),
				document.getCreatedAt(), versions.stream().map(DocumentVersionResponse::from).toList());
	}
}
