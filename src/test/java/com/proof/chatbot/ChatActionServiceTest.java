package com.proof.chatbot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.proof.application.dto.ApplicationDetailResponse;
import com.proof.application.entity.ApplicationStatus;
import com.proof.application.service.ApplicationService;
import com.proof.chatbot.dto.ChatDto.ActionArgs;
import com.proof.chatbot.dto.ChatDto.ChatAction;
import com.proof.chatbot.dto.ChatDto.ChatActionRequest;
import com.proof.chatbot.dto.ChatDto.ChatItem;
import com.proof.chatbot.dto.ChatDto.ChatResponse;
import com.proof.chatbot.service.ChatActionService;
import com.proof.company.entity.ApprovalStatus;
import com.proof.company.repository.CompanyRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.service.BookmarkService;
import com.proof.posting.service.PostingService;
import com.proof.posting.service.PostingService.CompanyPostingSummary;
import com.proof.user.entity.UserRole;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 챗봇이 지원자 정보를 볼 수 있는 회원에게만, 정해진 만큼만 보여 주는지 확인한다. DB 와 Gemini 는 쓰지 않는다. */
class ChatActionServiceTest {

    private static final long COMPANY_ID = 7L;
    private static final long POSTING_ID = 100L;
    private static final LoginUser COMPANY = new LoginUser(1L, UserRole.COMPANY, COMPANY_ID);
    private static final LoginUser PERSONAL = new LoginUser(2L, UserRole.PERSONAL, null);

    private final PostingService postingService = mock(PostingService.class);
    private final ApplicationService applicationService = mock(ApplicationService.class);
    private final BookmarkService bookmarkService = mock(BookmarkService.class);
    private final CompanyRepository companyRepository = mock(CompanyRepository.class);
    private final ChatActionService service = new ChatActionService(
            postingService, applicationService, bookmarkService, companyRepository);

    @ParameterizedTest
    @ValueSource(strings = {"MY_POSTINGS", "POSTING_APPLICANTS", "NEW_APPLICANTS"})
    @DisplayName("승인 안 된 기업은 공고와 지원자를 조회하지 못한다")
    void blocksUnapprovedCompany(String action) {
        approved(false);

        ChatResponse response = run(COMPANY, action);

        assertThat(response.answer()).isEqualTo("기업 승인이 끝나면 볼 수 있어요.");
        assertThat(response.items()).isEmpty();
        verifyNoInteractions(postingService, applicationService);
    }

    @Test
    @DisplayName("승인 안 된 기업이 [지원자 보기] 주소를 직접 불러도 막힌다")
    void blocksUnapprovedCompanyOnConfirm() {
        approved(false);

        assertThatThrownBy(() -> service.confirm(COMPANY, new ChatActionRequest("POSTING_APPLICANTS", POSTING_ID)))
                .isInstanceOfSatisfying(ProofException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.COMPANY_NOT_APPROVED));
        verifyNoInteractions(postingService, applicationService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"MY_POSTINGS", "POSTING_APPLICANTS", "NEW_APPLICANTS"})
    @DisplayName("개인 회원은 기업 작업을 쓰지 못한다")
    void blocksPersonalUser(String action) {
        assertThat(run(PERSONAL, action).items()).isEmpty();
        assertThatThrownBy(() -> service.confirm(PERSONAL, new ChatActionRequest(action, POSTING_ID)))
                .isInstanceOfSatisfying(ProofException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        verifyNoInteractions(postingService, applicationService);
    }

    @Test
    @DisplayName("지원자가 7명이면 매칭률 높은 5명만 보여 주고, 이름은 문장에 넣지 않는다")
    void showsTopFiveApplicants() {
        approved(true);
        when(postingService.listForCompany(COMPANY)).thenReturn(List.of(posting(7)));
        when(applicationService.list(COMPANY, POSTING_ID)).thenReturn(List.of(
                applicant(1, "지원자A", "40"),
                applicant(2, "지원자B", "90"),
                applicant(3, "지원자C", null),
                applicant(4, "지원자D", "70"),
                applicant(5, "지원자E", "100"),
                applicant(6, "지원자F", "55"),
                applicant(7, "지원자G", "80")));

        ChatResponse response = run(COMPANY, "POSTING_APPLICANTS");

        assertThat(response.items()).extracting(ChatItem::title)
                .containsExactly("지원자E", "지원자B", "지원자G", "지원자D", "지원자F");
        assertThat(response.items()).extracting(ChatItem::note)
                .containsExactly("매칭률 100%", "매칭률 90%", "매칭률 80%", "매칭률 70%", "매칭률 55%");
        // 문장은 다음 질문 때 Gemini 로 가므로 지원자 이름이 있으면 안 된다.
        assertThat(response.answer())
                .contains("7명", "매칭률 높은 순으로 5명")
                .doesNotContain("지원자A", "지원자B", "지원자C", "지원자D", "지원자E", "지원자F", "지원자G");
    }

    private void approved(boolean approved) {
        when(companyRepository.existsByIdAndApprovalStatus(COMPANY_ID, ApprovalStatus.APPROVED))
                .thenReturn(approved);
    }

    private ChatResponse run(LoginUser me, String action) {
        return service.run(me, new ChatAction(action, new ActionArgs("", "", "")), null, List.of());
    }

    private static CompanyPostingSummary posting(long applicants) {
        return new CompanyPostingSummary(
                POSTING_ID, "백엔드 개발자", PostingStatus.OPEN, null, null,
                "백엔드", "신입", "정규직", "서울", applicants, applicants);
    }

    private static ApplicationDetailResponse applicant(long id, String name, String matchRate) {
        return ApplicationDetailResponse.builder()
                .applicationId(id)
                .applicantName(name)
                .status(ApplicationStatus.SUBMITTED)
                .matchRate(matchRate == null ? null : new BigDecimal(matchRate))
                .build();
    }
}
