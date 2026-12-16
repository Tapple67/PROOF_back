package com.proof.chatbot.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class ChatDto {

    private ChatDto() {}

    /** 프론트 → Spring. role 은 받지 않고 로그인 정보에서 채운다. */
    public record ChatRequest(
            @NotBlank @Size(max = 500) String message,
            @Size(max = 20) List<@Valid ChatTurn> history,
            @Size(max = 200) String page) {}

    public record ChatTurn(
            @NotBlank @Pattern(regexp = "user|assistant") String role,
            @NotBlank @Size(max = 2000) String text) {}

    /** Spring → 프론트 (Python 응답 그대로) */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatResponse(String answer, List<String> suggestions, List<MenuLink> menus) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MenuLink(String menu, String label) {}
}
