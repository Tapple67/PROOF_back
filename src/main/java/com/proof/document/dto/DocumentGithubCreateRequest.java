package com.proof.document.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DocumentGithubCreateRequest(
		@NotBlank @Size(max = 200) String title,
		@NotBlank @Size(max = 500) String repoUrl) {
}
