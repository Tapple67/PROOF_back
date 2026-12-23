package com.proof.posting.dto;

import java.time.LocalDateTime;

import com.proof.posting.entity.PostingStatus;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
public class PostingUpdateRequest {
    // 공고 등록 화면과 같은 입력 항목을 수정
    @NotBlank
    @Size(max = 200)
    private String title;

    @Size(max = 50)
    private String jobCategory;

    @Size(max = 20)
    private String careerLevel;

    @Size(max = 20)
    private String employmentType;

    @Size(max = 100)
    private String location;

    @Size(max = 500)
    @Pattern(regexp = "https?://\\S+", message = "http:// 또는 https://로 시작하는 주소를 입력해 주세요.")
    private String sourceUrl;

    // 마감 일시는 현재 시각 이후만 허용한다.
    @Future(message = "마감 일시는 현재 시각 이후로 설정해 주세요.")
    private LocalDateTime closeAt;

    @Size(max = 500)
    private String keywords;

    // 첨부 파일이 있는 공고는 본문을 생략할 수 있다.
    @ToString.Exclude
    private String description;

    @NotNull
    private PostingStatus status;
}
