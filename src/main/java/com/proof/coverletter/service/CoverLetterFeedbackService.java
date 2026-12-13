package com.proof.coverletter.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.proof.coverletter.dto.CoverLetterDto.AnswerInput;
import com.proof.coverletter.dto.CoverLetterDto.Detail;
import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.entity.ParseStatus;
import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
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
    private final DocumentRepository documents;
    private final DocumentVersionRepository versions;
    private final RestClient pythonClient;

    public CoverLetterFeedbackService(
            CoverLetterService coverLetters,
            PostingService postings,
            DocumentRepository documents,
            DocumentVersionRepository versions,
            @Value("${proof.python.base-url:http://127.0.0.1:8000}") String baseUrl,
            @Value("${proof.python.internal-api-key:${INTERNAL_API_KEY:}}") String internalApiKey) {
        this.coverLetters = coverLetters;
        this.postings = postings;
        this.documents = documents;
        this.versions = versions;

        // 기존 Python 연동과 같은 HTTP/1.1 설정을 사용한다.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(120));

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory);

        if (!internalApiKey.isBlank()) {
            builder.defaultHeader("X-Internal-Key", internalApiKey);
        }

        this.pythonClient = builder.build();
    }

    // 기존 작성 화면에서 저장한 자소서 문항을 첨삭한다.
    public Feedback review(Long userId, Long documentId, Long versionId, Integer questionNo) {
        Detail detail = coverLetters.detail(userId, documentId, versionId);
        AnswerInput answer = detail.answers().stream()
                .filter(item -> questionNo.equals(item.questionNo()))
                .findFirst()
                .orElseThrow(() -> new ProofException(
                        ErrorCode.NOT_FOUND, "선택한 버전에서 문항을 찾을 수 없어요."));

        String answerText = answer.answer().strip();
        if (answerText.isEmpty()) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "답변을 작성하고 저장해 주세요.");
        }
        validateAnswerLength(answerText);

        Long postingId = detail.document().postingId();
        if (postingId == null) {
            throw new ProofException(ErrorCode.CONFLICT, "연결된 채용공고가 없어요.");
        }

        List<FeedbackItem> items = requestFeedback(
                postingId, documentId, versionId,
                "q" + questionNo, answer.question(), answerText, answer.charLimit());

        return new Feedback(versionId, questionNo, items);
    }

    // 로그인한 사용자가 선택한 이력서 버전의 자기소개 원문을 읽는다.
    public String resumeText(Long userId, Long documentId, Long versionId) {
        Document document = documents.findByIdAndUser_Id(documentId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        if (document.getDocType() != DocType.RESUME) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "이력서 자료를 선택해 주세요.");
        }

        DocumentVersion version = versions
                .findByIdAndDocument_IdAndDocument_User_Id(versionId, documentId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        if (version.getParseStatus() != ParseStatus.DONE) {
            throw new ProofException(ErrorCode.CONFLICT, "추출이 완료된 이력서 버전을 선택해 주세요.");
        }

        String text = version.getExtractedCoverLetterText();
        if (text == null || text.isBlank()) {
            throw new ProofException(
                    ErrorCode.CONFLICT, "이력서에서 추출해 저장한 자기소개가 없어요.");
        }

        return text;
    }

    // 이력서에 저장된 자기소개를 선택한 공고의 요건과 비교한다.
    public ResumeFeedback reviewResume(Long userId, Long documentId, Long versionId, Long postingId) {
        String text = resumeText(userId, documentId, versionId);
        validateAnswerLength(text);

        List<FeedbackItem> items = requestFeedback(
                postingId, documentId, versionId,
                "resume-intro", "이력서에 포함된 자기소개", text, null);

        return new ResumeFeedback(postingId, documentId, versionId, items);
    }

    private void validateAnswerLength(String text) {
        if (text.codePointCount(0, text.length()) > MAX_FEEDBACK_ANSWER_LENGTH) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "첨삭을 요청할 본문은 5,000자 이하여야 해요.");
        }
    }

    // 자소서 문항과 이력서 자기소개는 기존 Python 첨삭 API를 공통으로 사용한다.
    private List<FeedbackItem> requestFeedback(
            Long postingId, Long documentId, Long versionId,
            String questionId, String question, String answer, Integer charLimit) {
        PostingDetailResponse posting = postings.detail(postingId);
        List<RequirementResponse> requirements = posting.getRequirements();
        List<String> required = keywords(requirements, RequirementKind.REQUIRED);
        List<String> preferred = keywords(requirements, RequirementKind.PREFERRED);
        List<String> talent = keywords(requirements, RequirementKind.TALENT);

        if (required.isEmpty() && preferred.isEmpty() && talent.isEmpty()) {
            throw new ProofException(
                    ErrorCode.CONFLICT, "선택한 공고에 첨삭에 사용할 요건이 아직 없어요.");
        }

        Map<String, Object> postingBody = new LinkedHashMap<>();
        postingBody.put("company", posting.getOrgName());
        postingBody.put("job_title", posting.getTitle());
        postingBody.put("required", required);
        postingBody.put("preferred", preferred);
        postingBody.put("talent_keywords", talent);

        Map<String, Object> questionBody = new LinkedHashMap<>();
        questionBody.put("id", questionId);
        questionBody.put("question", question);
        questionBody.put("answer", answer);
        questionBody.put("char_limit", charLimit);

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
                        ErrorCode.INTERNAL_ERROR, "요청한 본문의 첨삭 결과를 찾지 못했어요."));

        if (result.reasons() == null) {
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "첨삭 결과에 보완점 목록이 없어요.");
        }

        return result.reasons().stream()
                .filter(item -> item.type() != null && FEEDBACK_TYPES.contains(item.type()))
                .toList();
    }

    private static List<String> keywords(
            List<RequirementResponse> requirements, RequirementKind kind) {
        return requirements.stream()
                .filter(requirement -> requirement.getKind() == kind)
                .map(requirement -> {
                    String keyword = requirement.getKeyword();
                    return keyword == null || keyword.isBlank() ? requirement.getContent() : keyword;
                })
                .filter(value -> value != null && !value.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
    }

    public record Feedback(Long versionId, Integer questionNo, List<FeedbackItem> items) {}

    public record ResumeFeedback(
            Long postingId, Long documentId, Long versionId, List<FeedbackItem> items) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FeedbackItem(String type, String title, String description) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonResponse(List<PythonResult> results) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonResult(String id, List<FeedbackItem> reasons) {}
}