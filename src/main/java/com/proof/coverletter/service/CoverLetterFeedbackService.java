package com.proof.coverletter.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.proof.coverletter.dto.CoverLetterDto.AnswerInput;
import com.proof.coverletter.dto.CoverLetterDto.Detail;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.RequirementResponse;
import com.proof.posting.entity.RequirementKind;
import com.proof.posting.service.PostingService;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class CoverLetterFeedbackService {

    private static final Logger log = LoggerFactory.getLogger(CoverLetterFeedbackService.class);
    private static final int MAX_FEEDBACK_ANSWER_LENGTH = 5000;
    private static final Set<String> FEEDBACK_TYPES = Set.of("missing", "supplement", "talent");

    private final CoverLetterService coverLetters;
    private final PostingService postings;
    private final RestClient pythonClient;

    public CoverLetterFeedbackService(
            CoverLetterService coverLetters,
            PostingService postings,
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String baseUrl,
            @Value("${proof.python.internal-api-key:${INTERNAL_API_KEY:}}") String internalApiKey) {
        this.coverLetters = coverLetters;
        this.postings = postings;

        // 기존 Python 연동과 같은 HTTP/1.1 설정을 사용한다.
        HttpClient httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(120));

        RestClient.Builder builder = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory);

        if (!internalApiKey.isBlank()) {
            builder.defaultHeader("X-Internal-Key", internalApiKey);
        }
        this.pythonClient = builder.build();
    }

    public Feedback review(Long userId, Long documentId, Long versionId, Integer questionNo) {
        // 기존 상세 조회를 사용해 로그인한 회원의 자소서와 해당 버전인지 확인한다.
        Detail detail = coverLetters.detail(userId, documentId, versionId);
        AnswerInput answer = detail.answers().stream()
                .filter(item -> questionNo.equals(item.questionNo()))
                .findFirst()
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND, "선택한 버전에서 문항을 찾을 수 없어요."));

        String answerText = answer.answer().strip();
        if (answerText.isEmpty()) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "답변을 작성하고 저장해 주세요.");
        }

        if (answerText.codePointCount(0, answerText.length()) > MAX_FEEDBACK_ANSWER_LENGTH) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "첨삭을 요청할 답변은 5,000자 이하여야 해요.");
        }

        Long postingId = detail.document().postingId();
        if (postingId == null) {
            throw new ProofException(ErrorCode.CONFLICT, "연결된 채용공고가 없어요.");
        }

        // 자소서에 연결된 공고의 현재 필수·우대 요건과 인재상 키워드를 조회한다.
        PostingDetailResponse posting = postings.detail(postingId);
        List<RequirementResponse> requirements = posting.getRequirements();
        List<String> required = keywords(requirements, RequirementKind.REQUIRED);
        List<String> preferred = keywords(requirements, RequirementKind.PREFERRED);
        List<String> talent = keywords(requirements, RequirementKind.TALENT);

        if (required.isEmpty() && preferred.isEmpty() && talent.isEmpty()) {
            throw new ProofException(
                    ErrorCode.CONFLICT, "연결된 공고의 첨삭에 사용할 요건이 아직 없어요.");
        }

        String questionId = "q" + questionNo;
        Map<String, Object> postingBody = new LinkedHashMap<>();
        postingBody.put("company", posting.getOrgName());
        postingBody.put("job_title", posting.getTitle());
        postingBody.put("required", required);
        postingBody.put("preferred", preferred);
        postingBody.put("talent_keywords", talent);

        Map<String, Object> questionBody = new LinkedHashMap<>();
        questionBody.put("id", questionId);
        questionBody.put("question", answer.question());
        questionBody.put("answer", answerText);
        questionBody.put("char_limit", answer.charLimit());

        // 선택한 저장 문항 한 건을 Python의 기존 첨삭 API에 전달한다.
        PythonResponse response;
        try {
            response = pythonClient.post()
                    .uri("/feedback")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "posting", postingBody,
                            "questions", List.of(questionBody),
                            "experiences", List.of()))
                    .retrieve()
                    .body(PythonResponse.class);
        } catch (RestClientException exception) {
            log.warn("자소서 첨삭 요청 실패. documentId={}, versionId={}, errorType={}",
                    documentId, versionId, exception.getClass().getSimpleName());
            throw new ProofException(
                    ErrorCode.INTERNAL_ERROR, "첨삭 서버에서 응답을 받지 못했어요.");
        }

        if (response == null || response.results() == null) {
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "첨삭 결과가 비어 있어요.");
        }

        PythonResult result = response.results().stream()
                .filter(item -> questionId.equals(item.id()))
                .findFirst()
                .orElseThrow(() -> new ProofException(
                        ErrorCode.INTERNAL_ERROR, "요청한 문항의 첨삭 결과를 찾지 못했어요."));

        if (result.reasons() == null) {
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "문항의 보완점 응답이 비어 있어요.");
        }

        // 화면에 필요한 누락·보완·인재상 관련 항목만 반환한다.
        List<FeedbackItem> items = result.reasons().stream()
                .filter(item -> item.type() != null && FEEDBACK_TYPES.contains(item.type()))
                .toList();

        return new Feedback(versionId, questionNo, items);
    }

    private static List<String> keywords(List<RequirementResponse> requirements, RequirementKind kind) {
        return requirements.stream().filter(requirement -> requirement.getKind() == kind)
                .map(requirement -> {
                    String keyword = requirement.getKeyword();
                    return keyword == null || keyword.isBlank() ? requirement.getContent(): keyword;
                })
                .filter(value -> value != null && !value.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
    }

    public record Feedback(Long versionId, Integer questionNo, List<FeedbackItem> items) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FeedbackItem(String type, String title, String description) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonResponse(List<PythonResult> results) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonResult(String id, List<FeedbackItem> reasons) {}
}