package com.proof.chatbot.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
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

    /** Python → Spring. action 은 Spring 이 실행할 작업이고, 이용 안내면 null 이다. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PythonChatResponse(
            String answer, List<String> suggestions, List<MenuLink> menus, ChatAction action) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ChatAction(String name, ActionArgs args) {}

    /** 공고를 찾는 조건. 말하지 않은 조건은 빈 글자로 온다. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ActionArgs(
            String keyword,
            @JsonProperty("job_category") String jobCategory,
            @JsonProperty("career_level") String careerLevel) {}

    /**
     * Spring → 프론트
     * <p>items: 작업을 실행한 결과 카드 (없으면 빈 목록) · confirm: 실행하기 전에 물어볼 작업 (없으면 null)
     */
    public record ChatResponse(
            String answer, List<String> suggestions, List<MenuLink> menus,
            List<ChatItem> items, ChatConfirm confirm) {}

    /** 카드를 눌렀을 때 열 화면. 주소는 프론트(ChatbotWidget.jsx)가 정한다. */
    public enum ItemKind {
        POSTING,     // 개인: 공고 상세
        INTERVIEW,   // 개인: 모의 면접 진행 화면 (id 는 모의 면접 번호)
        INTERVIEW_RESULT, // 개인: 모의 면접 결과 화면 (위와 같음)
        MY_POSTING,  // 기업: 그 공고의 지원자 목록
        MY_DRAFT,    // 기업: 임시 저장한 공고 이어서 작성
        APPLICANT    // 기업: 지원서 상세 (id 는 지원서 번호)
    }

    /**
     * 결과 카드
     * <p>note: 덧붙일 정보 (지원자 수, 매칭률 등. 없으면 null) · open: false 면 게시가 끝나 상세 화면을 열 수 없다
     * <p>action: 카드에 붙일 버튼의 작업 (없으면 null)
     */
    public record ChatItem(
            ItemKind kind, Long id, String title, String orgName, LocalDateTime closeAt, String status,
            String note, boolean open, String action) {}

    /** [확인]을 누르면 프론트가 action 과 targetId 를 /api/v1/chat/actions 로 보낸다. */
    public record ChatConfirm(String action, Long targetId, String label) {}

    /** 프론트 → Spring. 사용자가 확인한 작업 */
    public record ChatActionRequest(@NotBlank String action, @NotNull @Positive Long targetId) {}

    public record ChatActionResponse(String answer, List<MenuLink> menus, List<ChatItem> items) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record MenuLink(String menu, String label) {}
}
