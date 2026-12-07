package com.proof.experience.dto;

import com.proof.experience.entity.ExperienceSpace;
import com.proof.experience.entity.NodeCategory;
import com.proof.experience.entity.NodeField;
import com.proof.experience.entity.NodeType;
import java.time.LocalDateTime;

public record ExperienceResponse(
		Long experienceId, Long parentId, NodeType nodeType, NodeCategory category,
		NodeField fieldType, String title, String content, Long versionId,
		String sourceLocation, Integer sortOrder, Boolean isEdited, LocalDateTime updatedAt) {

	public static ExperienceResponse from(ExperienceSpace experience) {
		return new ExperienceResponse(experience.getId(),
				experience.getParent() == null ? null : experience.getParent().getId(),
				experience.getNodeType(), experience.getCategory(), experience.getFieldType(),
				experience.getTitle(), experience.getContent(),
				experience.getVersion() == null ? null : experience.getVersion().getId(),
				experience.getSourceLocation(), experience.getSortOrder(), experience.getIsEdited(),
				experience.getUpdatedAt());
	}
}
