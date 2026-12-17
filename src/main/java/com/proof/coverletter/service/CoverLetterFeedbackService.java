package com.proof.coverletter.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.proof.coverletter.dto.FeedbackResult;
import com.proof.coverletter.dto.FeedbackResult.Edit;
import com.proof.coverletter.dto.FeedbackResult.Guide;
import com.proof.coverletter.entity.CoverLetterFeedback;
import com.proof.coverletter.repository.CoverLetterFeedbackRepository;
import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.entity.ParseStatus;
import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.experience.dto.ExperienceResponse;
import com.proof.experience.entity.NodeType;
import com.proof.experience.service.ExperienceSpaceService;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.posting.dto.PostingDetailResponse;
import com.proof.posting.dto.RequirementResponse;
import com.proof.posting.entity.RequirementKind;
import com.proof.posting.repository.PostingRepository;
import com.proof.posting.service.PostingService;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class CoverLetterFeedbackService {

    private static final Logger log = LoggerFactory.getLogger(CoverLetterFeedbackService.class);
    private static final int MAX_FEEDBACK_ANSWER_LENGTH = 5000;
    private static final String QUESTION_ID = "resume-intro";

    private final CoverLetterFeedbackRepository feedbacks;
    private final PostingService postings;
    private final PostingRepository postingRepository;
    private final DocumentRepository documents;
    private final DocumentVersionRepository versions;
    private final ExperienceSpaceService experiences;
    private final RestClient pythonClient;
    private final TransactionTemplate saveTransaction;

    public CoverLetterFeedbackService(
            CoverLetterFeedbackRepository feedbacks,
            PostingService postings,
            PostingRepository postingRepository,
            DocumentRepository documents,
            DocumentVersionRepository versions,
            ExperienceSpaceService experiences,
            @Qualifier("pythonClient") RestClient pythonClient,
            PlatformTransactionManager transactionManager) {
        this.feedbacks = feedbacks;
        this.postings = postings;
        this.postingRepository = postingRepository;
        this.documents = documents;
        this.versions = versions;
        this.experiences = experiences;
        this.pythonClient = pythonClient;

        // 첨삭을 기다리는 동안 DB 트랜잭션을 잡지 않도록 저장할 때만 연다.
        this.saveTransaction = new TransactionTemplate(transactionManager);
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

    // 같은 이력서 버전과 현재 공고 버전으로 저장해 둔 첨삭 결과를 찾는다.
    public ResumeFeedback savedFeedback(Long userId, Long documentId, Long versionId, Long postingId) {
        if (!versions.existsByIdAndDocument_IdAndDocument_User_Id(versionId, documentId, userId)) {
            throw new ProofException(ErrorCode.NOT_FOUND);
        }

        Integer postingVersion = postings.detail(postingId).getCurrentVersion();
        return feedbacks.findByVersion_IdAndPosting_IdAndPostingVersion(versionId, postingId, postingVersion)
                .map(feedback -> new ResumeFeedback(feedback.getCreatedAt(), false, feedback.getResult()))
                .orElse(null);
    }

    // 이력서에 저장된 자기소개를 선택한 공고의 요건과 비교하고 결과를 저장한다.
    public ResumeFeedback reviewResume(Long userId, Long documentId, Long versionId, Long postingId) {
        String text = resumeText(userId, documentId, versionId);
        validateAnswerLength(text);

        PostingDetailResponse posting = postings.detail(postingId);
        FeedbackResult result = requestFeedback(userId, posting, documentId, versionId, text);

        return saveTransaction.execute(status ->
                save(userId, documentId, versionId, posting, result));
    }

    private ResumeFeedback save(
            Long userId, Long documentId, Long versionId,
            PostingDetailResponse posting, FeedbackResult result) {
        // 같은 첨삭을 동시에 요청해도 한 행만 남도록 자료를 잠그고 저장한다.
        documents.findOwnedDocumentForUpdate(documentId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        CoverLetterFeedback feedback = feedbacks
                .findByVersion_IdAndPosting_IdAndPostingVersion(
                        versionId, posting.getId(), posting.getCurrentVersion())
                .orElseGet(() -> CoverLetterFeedback.create(
                        versions.getReferenceById(versionId),
                        postingRepository.getReferenceById(posting.getId()),
                        posting.getCurrentVersion()));

        // AI가 이번에 고칠 문장을 찾지 못했으면 전에 받은 추천 문장을 남긴다.
        FeedbackResult previous = feedback.getResult();
        boolean editsKept = result.edits().isEmpty() && previous != null && !previous.edits().isEmpty();

        feedback.update(editsKept ? result.withEdits(previous.edits()) : result);
        feedbacks.save(feedback);
        return new ResumeFeedback(feedback.getCreatedAt(), editsKept, feedback.getResult());
    }

    private void validateAnswerLength(String text) {
        if (text.codePointCount(0, text.length()) > MAX_FEEDBACK_ANSWER_LENGTH) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "첨삭을 요청할 본문은 5,000자 이하여야 해요.");
        }
    }

    private FeedbackResult requestFeedback(
            Long userId, PostingDetailResponse posting, Long documentId, Long versionId, String text) {
        List<RequirementResponse> requirements = posting.getRequirements();
        List<String> required = keywords(requirements, RequirementKind.REQUIRED);
        List<String> preferred = keywords(requirements, RequirementKind.PREFERRED);
        List<String> duties = keywords(requirements, RequirementKind.DUTY);
        List<String> talent = keywords(requirements, RequirementKind.TALENT);

        if (required.isEmpty() && preferred.isEmpty() && duties.isEmpty() && talent.isEmpty()) {
            throw new ProofException(
                    ErrorCode.CONFLICT, "선택한 공고에 첨삭에 사용할 요건이 아직 없어요.");
        }

        Map<String, Object> postingBody = new LinkedHashMap<>();
        postingBody.put("company", posting.getOrgName());
        postingBody.put("job_title", posting.getTitle());
        postingBody.put("required", required);
        postingBody.put("preferred", preferred);
        postingBody.put("duties", duties);
        postingBody.put("talent_keywords", talent);

        Map<String, Object> questionBody = new LinkedHashMap<>();
        questionBody.put("id", QUESTION_ID);
        questionBody.put("question", "이력서에 포함된 자기소개");
        questionBody.put("answer", text);

        PythonResponse response;
        try {
            response = pythonClient.post()
                    .uri("/feedback")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "posting", postingBody,
                            "questions", List.of(questionBody),
                            "experiences", experienceBodies(userId)))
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
                .filter(item -> QUESTION_ID.equals(item.id()))
                .findFirst()
                .orElseThrow(() -> new ProofException(
                        ErrorCode.INTERNAL_ERROR, "요청한 본문의 첨삭 결과를 찾지 못했어요."));

        if (result.suggestions() == null || result.requirements() == null) {
            throw new ProofException(ErrorCode.INTERNAL_ERROR, "첨삭 결과에 보완점 목록이 없어요.");
        }

        return new FeedbackResult(
                result.suggestions().stream()
                        .map(CoverLetterFeedbackService::edit)
                        .toList(),
                result.requirements().stream()
                        .filter(item -> "NEEDS_WORK".equals(item.verdict()))
                        .map(item -> new Guide(item.kind(), item.keyword(), item.feedback()))
                        .toList(),
                result.requirements().stream()
                        .filter(item -> "REQUIRED".equals(item.kind()) && "MISSING".equals(item.verdict()))
                        .map(PythonRequirement::keyword)
                        .toList());
    }

    // 경험 공간의 항목마다 세부 내용을 묶어, 자기소개에 없는 사실도 첨삭 근거로 쓰게 한다.
    private List<Map<String, String>> experienceBodies(Long userId) {
        List<ExperienceResponse> nodes = experiences.list(userId);
        Map<Long, String> categoryTitles = nodes.stream()
                .filter(node -> node.nodeType() == NodeType.CATEGORY)
                .collect(Collectors.toMap(ExperienceResponse::experienceId, ExperienceResponse::title));
        Map<Long, List<ExperienceResponse>> fields = nodes.stream()
                .filter(node -> node.nodeType() == NodeType.FIELD)
                .collect(Collectors.groupingBy(ExperienceResponse::parentId));

        return nodes.stream()
                .filter(node -> node.nodeType() == NodeType.ITEM)
                .map(item -> Map.of(
                        "id", "exp-" + item.experienceId(),
                        "source", categoryTitles.get(item.parentId()) + " › " + item.title(),
                        "content", Stream.concat(
                                        Stream.of(item.title()),
                                        fields.getOrDefault(item.experienceId(), List.of()).stream()
                                                .map(field -> field.title() + ": " + field.content()))
                                .collect(Collectors.joining("\n"))))
                .toList();
    }

    private static Edit edit(PythonSuggestion suggestion) {
        String type = "TALENT".equals(suggestion.reasonType()) ? "talent" : "supplement";
        String source = suggestion.evidenceSource() == null ? "지원자 원문" : suggestion.evidenceSource();
        return new Edit(type, suggestion.title(), "근거: " + source,
                suggestion.beforeText(), suggestion.afterText());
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

    // editsKept는 이번에 새 추천 문장이 없어 전에 받은 문장을 그대로 보여 준다는 뜻이다.
    public record ResumeFeedback(LocalDateTime createdAt, boolean editsKept, FeedbackResult result) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonResponse(List<PythonResult> results) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonResult(
            String id, List<PythonSuggestion> suggestions, List<PythonRequirement> requirements) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonSuggestion(
            @JsonProperty("reason_type") String reasonType,
            String title,
            @JsonProperty("before_text") String beforeText,
            @JsonProperty("after_text") String afterText,
            @JsonProperty("evidence_source") String evidenceSource) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PythonRequirement(String kind, String keyword, String verdict, String feedback) {}
}