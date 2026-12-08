package com.proof.application.dto;

import com.proof.application.entity.ApplicationStatus;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor 
public class ApplicationStatusUpdateRequest {
    @NotNull
    private ApplicationStatus status;
}
