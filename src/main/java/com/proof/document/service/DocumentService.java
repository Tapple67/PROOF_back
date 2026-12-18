package com.proof.document.service;

import com.proof.document.dto.*;
import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import com.proof.analysis.service.AnalysisCleanup;
import com.proof.document.repository.ChunkRepository;
import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
import com.proof.document.service.DocumentEmbeddingService.DocumentVersionSaved;
import com.proof.experience.repository.ExperienceSpaceRepository;
import com.proof.global.common.ErrorCode;
import com.proof.global.common.ProofException;
import com.proof.global.file.FileStorage;
import com.proof.user.entity.User;
import com.proof.user.repository.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DocumentService {

    private static final String DIRECTORY = "documents";
    private static final byte[] PDF_HEADER = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final DocumentRepository documents;
    private final DocumentVersionRepository versions;
    private final UserRepository users;
    private final ExperienceSpaceRepository experiences;
    private final ChunkRepository chunks;
    private final AnalysisCleanup analyses;
    private final FileStorage storage;
    private final GithubReadmeClient github;
    private final ApplicationEventPublisher events;

    // 이력서 또는 포트폴리오 PDF를 새 자료의 첫 버전으로 등록한다.
    @Transactional
    public DocumentDetailResponse createPdf(Long userId, DocumentCreateRequest request) {
        if (request.docType() != DocType.RESUME && request.docType() != DocType.PORTFOLIO) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "자료 종류는 RESUME 또는 PORTFOLIO여야 합니다.");
        }

        MultipartFile file = request.file();
        String name = validatePdf(file);
        Document document = documents.save(Document.create(owner(userId), request.title().strip(), request.docType()));

        String key = storage.save(file, DIRECTORY);
        removeOnRollback(key);

        DocumentVersion version = versions.save(DocumentVersion.createPdf(document, 1, name, key));

        // 이벤트를 받은 서비스는 이 트랜잭션이 커밋된 뒤 Python을 호출한다.
        events.publishEvent(new DocumentVersionSaved(version.getId(), key));
        return DocumentDetailResponse.from(document, List.of(version));
    }

    // GitHub README 원문을 파일로 저장하고 첫 번째 자료 버전을 만든다.
    @Transactional
    public DocumentDetailResponse createGithub(Long userId, DocumentGithubCreateRequest request) {
        User user = owner(userId);
        GithubReadmeClient.Readme readme = github.fetch(request.repoUrl());
        Document document = documents.save(Document.create(user, request.title().strip(), DocType.GITHUB));

        String key = storage.saveText(readme.content(), DIRECTORY);
        removeOnRollback(key);

        DocumentVersion version = versions.save(DocumentVersion.createGithub(document, 1, "README.md", key, readme.repoUrl(), null));

        // README 버전이 커밋되면 문서 임베딩을 요청한다.
        events.publishEvent(new DocumentVersionSaved(version.getId(), key));

        return DocumentDetailResponse.from(document, List.of(version));
    }

    // 기존 PDF 자료에 새 버전을 추가하고 해당 버전의 임베딩을 요청한다.
    @Transactional
    public DocumentDetailResponse addPdfVersion(Long userId, Long documentId, DocumentVersionCreateRequest request) {
        MultipartFile file = request.file();
        String fileName = validatePdf(file);

        // 같은 자료에 버전 추가 요청이 동시에 들어와도 순서대로 처리한다.
        Document document = documents.findOwnedDocumentForUpdate(documentId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        if (document.getDocType() != DocType.RESUME && document.getDocType() != DocType.PORTFOLIO) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "이력서와 포트폴리오만 PDF 버전을 추가할 수 있습니다.");
        }

        List<DocumentVersion> existingVersions =
                versions.findAllByDocument_IdOrderByVersionNoDesc(documentId);
        int nextVersionNo = existingVersions.isEmpty() ? 1 : existingVersions.get(0).getVersionNo() + 1;

        String key = storage.save(file, DIRECTORY);
        removeOnRollback(key);

        DocumentVersion version = versions.save(DocumentVersion.createPdf(document, nextVersionNo, fileName, key));

        // 청크가 이번에 생성된 문서 버전에 연결되도록 그 버전의 DB ID를 전달한다.
        events.publishEvent(new DocumentVersionSaved(version.getId(), key));

        List<DocumentVersion> updatedVersions = new ArrayList<>();
        updatedVersions.add(version);
        updatedVersions.addAll(existingVersions);

        return DocumentDetailResponse.from(document, updatedVersions);
    }

    // 내 자료 목록에 각 자료의 최신 버전 정보를 붙여 반환한다.
    public List<DocumentListResponse> list(Long userId) {
        Map<Long, DocumentVersion> latest = versions.findLatestByUserId(userId).stream().collect(Collectors.toMap(v -> v.getDocument().getId(), v -> v));

        return documents.findAllByUser_IdOrderByIdDesc(userId).stream().map(document -> DocumentListResponse.from(document, latest.get(document.getId()))).toList();
    }

    // 로그인한 사용자의 자료 상세 정보와 전체 버전 목록을 조회한다.
    public DocumentDetailResponse detail(Long userId, Long id) {
        return DocumentDetailResponse.from(
                ownedDocument(userId, id),versions.findAllByDocument_IdOrderByVersionNoDesc(id));
    }

    // 사용자와 자료가 모두 일치하는 버전의 원본 파일을 읽는다.
    public OriginalFile original(Long userId, Long id, Long versionId) {
        DocumentVersion version = versions.findByIdAndDocument_IdAndDocument_User_Id(
                        versionId, id, userId).orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        if (!StringUtils.hasText(version.getS3Key())) {
            throw new ProofException(ErrorCode.NOT_FOUND, "저장된 원문이 없습니다.");
        }

        Resource resource = storage.read(version.getS3Key());
        if (!resource.exists() || !resource.isReadable()) {
            throw new ProofException(ErrorCode.NOT_FOUND, "저장된 원문을 찾을 수 없습니다.");
        }
        return new OriginalFile(version.getFileName(), version.getDocument().getDocType(), resource);
    }

    // 자료의 제목을 수정하고 기존 버전 목록과 함께 반환한다.
    @Transactional
    public DocumentDetailResponse rename(Long userId, Long id, DocumentUpdateRequest request) {
        Document document = ownedDocument(userId, id);
        document.rename(request.title().strip());

        return DocumentDetailResponse.from(document, versions.findAllByDocument_IdOrderByVersionNoDesc(id));
    }

    // 자료와 함께 그 자료로 만든 매칭 결과, 문단 조각, 경험, 첨삭 결과를 지운다.
    // 지원서에 쓰인 자료는 기업이 지원서를 봐야 하므로 지우지 않는다.
    @Transactional
    public void delete(Long userId, Long id) {
        Document document = ownedDocument(userId, id);
        List<DocumentVersion> existingVersions = versions.findAllByDocument_IdOrderByVersionNoDesc(id);

        List<Long> analysisIds = analyses.findIdsByDocumentId(id);
        if (analyses.usedByApplication(analysisIds)) {
            throw new ProofException(ErrorCode.CONFLICT, "지원에 사용한 자료는 삭제할 수 없어요.");
        }

        List<String> keys = existingVersions.stream()
                .map(DocumentVersion::getS3Key)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();

        try {
            // 참조하는 쪽부터 지운다: 매칭 결과 → 문단 조각 → 경험 → 버전 → 자료. 첨삭 결과는 DB가 함께 지운다.
            analyses.deleteAll(analysisIds);
            chunks.deleteAllByDocumentId(id);
            experiences.deleteAllByDocumentId(id);
            versions.deleteAll(existingVersions);
            versions.flush();
            documents.delete(document);
            documents.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ProofException(ErrorCode.CONFLICT, "다른 데이터에서 참조 중인 자료는 삭제할 수 없습니다.");
        }

        // DB 삭제가 확정된 뒤 원본 파일을 지운다.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                keys.forEach(storage::delete);
            }
        });
    }

    // 로그인한 회원의 엔티티를 조회한다.
    private User owner(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ProofException(ErrorCode.UNAUTHORIZED));
    }

    // 로그인한 사용자 소유의 자료만 조회한다.
    private Document ownedDocument(Long userId, Long id) {
        return documents.findByIdAndUser_Id(id, userId).orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));
    }

    // 등록이 롤백되면 파일 저장소에 남은 원본을 지운다.
    private void removeOnRollback(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    storage.delete(key);
                }
            }
        });
    }

    // 파일명과 실제 파일 앞부분의 PDF 헤더를 함께 검사한다.
    private static String validatePdf(MultipartFile file) {
        String name = file.getOriginalFilename();

        if (file.isEmpty() || name == null || name.length() > 255
                || name.contains("/") || name.indexOf(92) >= 0
                || name.chars().anyMatch(Character::isISOControl)
                || !name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "이력서와 포트폴리오는 PDF 파일만 등록할 수 있습니다.");
        }

        try (InputStream input = file.getInputStream()) {
            if (!Arrays.equals(input.readNBytes(PDF_HEADER.length), PDF_HEADER)) {
                throw new ProofException(ErrorCode.VALIDATION_FAILED, "파일에서 PDF 헤더를 찾을 수 없습니다.");
            }
        } catch (IOException e) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "업로드한 파일을 읽을 수 없습니다.");
        }
        return name;
    }
    /* 원본 파일 다운로드시 , 파일과 그 정보를 컨트롤러에 넘기기위한 객체 */
    public record OriginalFile(String fileName, DocType docType, Resource resource) {}
}