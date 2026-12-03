package com.proof.user.dto;

import com.proof.user.entity.User;
import com.proof.user.entity.UserRole;

public record SignUpResponse(Long userId, String email, String name, UserRole role) {

    // entity -> dto
	public static SignUpResponse from(User user) {
		return new SignUpResponse(user.getId(), user.getEmail(), user.getName(), user.getRole());
	}
}