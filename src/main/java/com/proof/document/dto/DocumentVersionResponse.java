package com.proof.document.dto;

import com.proof.document.entity.DocumentVersion;
import com.proof.document.entity.ParseStatus;
import java.time.LocalDateTime;

public record DocumentVersionResponse(
		Long versionId, Integer versionNo, String fileName, String repoUrl,
		String commitSha, ParseStatus parseStatus, LocalDateTime createdAt) {

	public static DocumentVersionResponse from(DocumentVersion version) {
		return new DocumentVersionResponse(version.getId(), version.getVersionNo(), version.getFileName(),
				version.getRepoUrl(), version.getCommitSha(), version.getParseStatus(), version.getCreatedAt());
	}
}
