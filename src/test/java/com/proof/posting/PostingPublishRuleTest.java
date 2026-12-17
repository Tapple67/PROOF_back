package com.proof.posting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import com.proof.global.common.ApiResponse;
import com.proof.global.common.ProofException;
import com.proof.global.security.LoginUser;
import com.proof.posting.dto.PostingCreateRequest;
import com.proof.posting.dto.PostingUpdateRequest;
import com.proof.posting.entity.PostingStatus;
import com.proof.posting.service.PostingService;
import com.proof.support.IntegrationTestSupport;
import com.proof.user.entity.UserRole;

/** 공고를 게시할 때 꼭 채워야 하는 칸 */
class PostingPublishRuleTest extends IntegrationTestSupport {

    private static final LoginUser ME = new LoginUser(COMPANY_USER_ID, UserRole.COMPANY, COMPANY_ID);
    private static final String BODY =
            "Java와 Spring Boot로 예약 서비스 API를 함께 개발할 신입 개발자를 찾습니다. JPA 사용 경험이 있으면 좋습니다.";

    @Autowired
    private PostingService postingService;

    @Test
    void 제목과_본문이_짧고_검색_조건이_비면_게시할_수_없다() {
        PostingCreateRequest request = new PostingCreateRequest();
        request.setTitle("ㅁㅁ");
        request.setDescription("ㅁㅁ");
        request.setStatus(PostingStatus.OPEN);

        assertRejected(() -> postingService.create(ME, request),
                "title", "jobCategory", "careerLevel", "employmentType", "location", "description");
    }

    @Test
    void 본문의_공백은_글자_수에_넣지_않는다() {
        PostingCreateRequest request = complete(PostingStatus.OPEN);
        request.setDescription("짧은 본문" + " \n".repeat(50) + "끝");

        assertRejected(() -> postingService.create(ME, request), "description");
    }

    @Test
    void 임시_저장은_덜_채워도_되지만_게시할_때는_검사한다() {
        PostingCreateRequest draft = new PostingCreateRequest();
        draft.setTitle("ㅁㅁ");
        draft.setDescription("ㅁㅁ");
        draft.setStatus(PostingStatus.DRAFT);
        Long id = postingService.create(ME, draft);

        PostingUpdateRequest publish = new PostingUpdateRequest();
        publish.setTitle("백엔드 개발자 채용");
        publish.setDescription(BODY);
        publish.setStatus(PostingStatus.OPEN);
        assertRejected(() -> postingService.update(ME, id, publish),
                "jobCategory", "careerLevel", "employmentType", "location");

        publish.setJobCategory("백엔드");
        publish.setCareerLevel("신입");
        publish.setEmploymentType("정규직");
        publish.setLocation("서울");
        assertThat(postingService.update(ME, id, publish)).isEqualTo(id);
    }

    @Test
    void 파일을_첨부하면_본문을_비워도_게시할_수_있다() {
        PostingCreateRequest request = complete(PostingStatus.OPEN);
        request.setDescription(null);

        assertThat(postingService.create(ME, request,
                new MockMultipartFile("file", "공고.pdf", "application/pdf", "%PDF-1.7 test".getBytes()))).isPositive();
    }

    private void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, String... fields) {
        assertThatThrownBy(action).isInstanceOfSatisfying(ProofException.class, exception ->
                assertThat(exception.getDetails())
                        .extracting(ApiResponse.FieldErrorDetail::field)
                        .containsExactly(fields));
    }

    private PostingCreateRequest complete(PostingStatus status) {
        PostingCreateRequest request = new PostingCreateRequest();
        request.setTitle("백엔드 개발자 채용");
        request.setJobCategory("백엔드");
        request.setCareerLevel("신입");
        request.setEmploymentType("정규직");
        request.setLocation("서울");
        request.setDescription(BODY);
        request.setStatus(status);
        return request;
    }
}
