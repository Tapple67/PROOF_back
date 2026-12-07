package com.proof.experience.dto;

import com.proof.experience.entity.NodeField;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ExperienceUpdateRequest(
		NodeField fieldType,
		@NotBlank @Size(max = 200) String title,
		String content,
		@Positive Long versionId,
		@Size(max = 200) String sourceLocation,
		@NotNull @PositiveOrZero Integer sortOrder) {
}
