package com.proof.experience.dto;

import com.proof.experience.entity.NodeCategory;
import com.proof.experience.entity.NodeField;
import com.proof.experience.entity.NodeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ExperienceCreateRequest(
		@Positive Long parentId,
		@NotNull NodeType nodeType,
		@NotNull NodeCategory category,
		NodeField fieldType,
		@NotBlank @Size(max = 200) String title,
		String content,
		@Positive Long versionId,
		@Size(max = 200) String sourceLocation,
		@PositiveOrZero Integer sortOrder) {
}
