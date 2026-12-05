package com.proof.document.dto;

import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import java.time.LocalDateTime;

public record DocumentListResponse(
		Long documentId, String title, DocType docType, LocalDateTime createdAt,
		DocumentVersionResponse latestVersion) {

	public static DocumentListResponse from(Document document, DocumentVersion latestVersion) {
		return new DocumentListResponse(document.getId(), document.getTitle(), document.getDocType(),
				document.getCreatedAt(), latestVersion == null ? null : DocumentVersionResponse.from(latestVersion));
	}
}
