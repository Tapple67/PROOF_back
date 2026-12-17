package com.proof.experience.service;

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.entity.ParseStatus;
import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.experience.dto.ExperienceResponse;
import com.proof.experience.entity.ExperienceSpace;
import com.proof.experience.entity.NodeCategory;
import com.proof.experience.entity.NodeField;
import com.proof.experience.entity.NodeType;
import com.proof.experience.repository.ExperienceSpaceRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.user.entity.User;

/** 경험 공간 — 자료에서 정리한 경험을 분류 → 항목 → 세부 내용으로 저장해 보여 준다 */
@Service
public class ExperienceSpaceService {

    private static final Logger log = LoggerFactory.getLogger(ExperienceSpaceService.class);

    private static final int MAX_SOURCE_LENGTH = 200;

    private final ExperienceSpaceRepository experiences;
    private final DocumentRepository documents;
    private final DocumentVersionRepository versions;
    private final TransactionTemplate transaction;
    private final RestClient pythonClient;

    public ExperienceSpaceService(
            ExperienceSpaceRepository experiences,
            DocumentRepository documents,
            DocumentVersionRepository versions,
            PlatformTransactionManager transactionManager,
            @Qualifier("pythonClient") RestClient pythonClient) {
        this.experiences = experiences;
        this.documents = documents;
        this.versions = versions;
        this.transaction = new TransactionTemplate(transactionManager);
        this.pythonClient = pythonClient;
    }

    // Python이 자료 하나에서 정리한 경험
    private record PythonExperiences(List<PythonItem> items) {
    }

    private record PythonItem(String title, String summary, List<PythonField> fields) {
    }

    private record PythonField(NodeField type, String content) {
    }

    @Transactional(readOnly = true)
    public List<ExperienceResponse> list(Long userId) {
        return experiences.findAllByUser_IdOrderBySortOrderAscIdAsc(userId).stream()
                .map(ExperienceResponse::from)
                .toList();
    }

    // 읽기가 끝난 가장 최신 버전을 경험별로 정리해 저장하고, 전체 경험 공간을 돌려준다.
    public List<ExperienceResponse> importDocument(Long userId, Long documentId) {
        Long versionId = transaction.execute(status -> latestVersion(userId, documentId).getId());

        // Gemini 응답을 기다리는 동안 DB 트랜잭션을 잡아 두지 않는다.
        List<PythonItem> items = requestItems(versionId);

        transaction.executeWithoutResult(status -> saveItems(userId, documentId, versionId, items));
        return transaction.execute(status -> list(userId));
    }

    private DocumentVersion latestVersion(Long userId, Long documentId) {
        Document document = documents.findByIdAndUser_Id(documentId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));
        categoryOf(document.getDocType());

        return versions.findAllByDocument_IdOrderByVersionNoDesc(documentId).stream()
                .filter(version -> version.getParseStatus() == ParseStatus.DONE)
                .findFirst()
                .orElseThrow(() -> new ProofException(
                        ErrorCode.CONFLICT, "자료를 다 읽은 뒤에 가져올 수 있어요."));
    }

    private static NodeCategory categoryOf(DocType docType) {
        return switch (docType) {
            case RESUME -> NodeCategory.RESUME;
            case PORTFOLIO -> NodeCategory.PORTFOLIO;
            case GITHUB -> NodeCategory.GITHUB;
            default -> throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "이력서, 포트폴리오, GitHub 자료만 가져올 수 있어요.");
        };
    }

    private List<PythonItem> requestItems(Long versionId) {
        PythonExperiences response;
        try {
            response = pythonClient.post()
                    .uri("/experience/extract")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("version_id", versionId))
                    .retrieve()
                    .body(PythonExperiences.class);
        } catch (RestClientException exception) {
            log.warn("경험 정리 요청 실패: versionId={}, errorType={}",
                    versionId, exception.getClass().getSimpleName());
            throw new ProofException(
                    ErrorCode.INTERNAL_ERROR, "자료를 정리하지 못했어요. 잠시 뒤 다시 시도해 주세요.");
        }

        if (response == null || response.items() == null || response.items().isEmpty()) {
            throw new ProofException(ErrorCode.CONFLICT, "이 자료에서 정리할 경험을 찾지 못했어요.");
        }
        return response.items();
    }

    // 같은 자료에서 전에 가져온 항목은 모두 지우고 새로 저장한다.
    private void saveItems(Long userId, Long documentId, Long versionId, List<PythonItem> items) {
        User user = lockOwner(userId);
        DocumentVersion version = versions
                .findByIdAndDocument_IdAndDocument_User_Id(versionId, documentId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        experiences.deleteAllByDocumentId(documentId);
        ExperienceSpace category = category(user, categoryOf(version.getDocument().getDocType()));
        int order = nextOrder(experiences.findAllByParent_Id(category.getId()));
        String source = sourceOf(version);
        for (PythonItem item : items) {
            ExperienceSpace parent = experiences.save(ExperienceSpace.create(
                    user, category, NodeType.ITEM, category.getCategory(), null,
                    item.title(), item.summary(), version, source, order++));

            int fieldOrder = 0;
            for (PythonField field : item.fields()) {
                experiences.save(ExperienceSpace.create(
                        user, parent, NodeType.FIELD, category.getCategory(), field.type(),
                        field.type().getLabel(), field.content(), version, source, fieldOrder++));
            }
        }
    }

    private User lockOwner(Long userId) {
        return experiences.findOwnerForUpdate(userId)
                .orElseThrow(() -> new ProofException(ErrorCode.UNAUTHORIZED));
    }

    private ExperienceSpace category(User user, NodeCategory category) {
        return experiences
                .findFirstByUser_IdAndNodeTypeAndCategoryOrderById(user.getId(), NodeType.CATEGORY, category)
                .orElseGet(() -> experiences.save(ExperienceSpace.create(
                        user, null, NodeType.CATEGORY, category, null,
                        categoryTitle(category), null, null, null, category.ordinal())));
    }

    private static String categoryTitle(NodeCategory category) {
        return switch (category) {
            case RESUME -> "이력서";
            case PORTFOLIO -> "포트폴리오";
            case GITHUB -> "GitHub";
        };
    }

    private static int nextOrder(List<ExperienceSpace> siblings) {
        return siblings.stream().mapToInt(ExperienceSpace::getSortOrder).max().orElse(-1) + 1;
    }

    // 화면에 보여 줄 원본 — PDF는 파일 이름, GitHub는 저장소 이름
    private static String sourceOf(DocumentVersion version) {
        String source = version.getRepoUrl() == null
                ? version.getFileName()
                : version.getRepoUrl().replaceFirst("^https?://(www\\.)?github\\.com/", "") + " README";
        return source == null || source.length() <= MAX_SOURCE_LENGTH
                ? source
                : source.substring(0, MAX_SOURCE_LENGTH);
    }
}
