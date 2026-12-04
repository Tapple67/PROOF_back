package com.proof.posting.dto;

import java.time.LocalDateTime;

import com.proof.posting.entity.PostingStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

@Data 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor 
public class PostingCreateRequest {
    @NotBlank 
    @Size(max = 200)
    private String title;

    @Size(max = 50)
    private String jobCategory;

    @Size(max = 20)
    private String careerLevel;

    private LocalDateTime closeAt;

    @Size(max = 500)
    private String keywords;

    @NotBlank 
    @ToString.Exclude
    private String description;

    // 누른 버튼에 따라 임시 저장(DRAFT) 또는 공고 게시(OPEN)를 전달한다.
    @NotNull
    private PostingStatus status;
}
