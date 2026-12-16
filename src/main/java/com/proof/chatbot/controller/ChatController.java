package com.proof.chatbot.controller;

import com.proof.chatbot.dto.ChatDto.ChatRequest;
import com.proof.chatbot.dto.ChatDto.ChatResponse;
import com.proof.chatbot.service.ChatService;
import com.proof.global.common.ApiResponse;
import com.proof.global.security.LoginUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chat")
@PreAuthorize("hasAnyRole('PERSONAL', 'COMPANY')")   // 관리자·비회원 제외
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    public ApiResponse<ChatResponse> chat(
            @AuthenticationPrincipal LoginUser me,
            @Valid @RequestBody ChatRequest request) {
        return ApiResponse.ok(chatService.chat(me, request));
    }
}
