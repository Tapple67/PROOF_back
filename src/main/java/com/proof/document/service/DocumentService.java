package com.proof.document.service;

import com.proof.document.dto.*;
import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import com.proof.document.entity.DocumentVersion;
import com.proof.document.repository.DocumentRepository;
import com.proof.document.repository.DocumentVersionRepository;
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
    private final FileStorage storage;
    private final GithubReadmeClient github;

    @Transactional
    public DocumentDetailResponse createPdf(Long userId, DocumentCreateRequest request) {
        if (request.docType() != DocType.RESUME && request.docType() != DocType.PORTFOLIO) {
            throw new ProofException(ErrorCode.VALIDATION_FAILED, "자료 종류는 RESUME 또는 PORTFOLIO여야 합니다.");
        }

        MultipartFile file = request.file();
        String name = validatePdf(file);
        Document document = documents.save(
                Document.create(owner(userId), request.title().strip(), request.docType()));

        String key = storage.save(file, DIRECTORY);
        removeOnRollback(key);

        DocumentVersion version = versions.save(DocumentVersion.createPdf(document, 1, name, key));
        return DocumentDetailResponse.from(document, List.of(version));
    }

    @Transactional
    public DocumentDetailResponse createGithub(Long userId, DocumentGithubCreateRequest request) {
        User user = owner(userId);
        GithubReadmeClient.Readme readme = github.fetch(request.repoUrl());
        Document document = documents.save(
                Document.create(user, request.title().strip(), DocType.GITHUB));

        String key = storage.saveText(readme.content(), DIRECTORY);
        removeOnRollback(key);

        DocumentVersion version = versions.save(
                DocumentVersion.createGithub(document, 1, "README.md", key, readme.repoUrl(), null));
        return DocumentDetailResponse.from(document, List.of(version));
    }

    @Transactional
    public DocumentDetailResponse addPdfVersion(
            Long userId, Long documentId, DocumentVersionCreateRequest request) {

        MultipartFile file = request.file();
        String fileName = validatePdf(file);

        Document document = documents.findOwnedDocumentForUpdate(documentId, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        if (document.getDocType() != DocType.RESUME && document.getDocType() != DocType.PORTFOLIO) {
            throw new ProofException(
                    ErrorCode.VALIDATION_FAILED, "이력서와 포트폴리오만 PDF 버전을 추가할 수 있습니다.");
        }

        List<DocumentVersion> existingVersions =
                versions.findAllByDocument_IdOrderByVersionNoDesc(documentId);
        int nextVersionNo = existingVersions.isEmpty()
                ? 1
                : existingVersions.get(0).getVersionNo() + 1;

        String key = storage.save(file, DIRECTORY);
        removeOnRollback(key);

        DocumentVersion version = versions.save(
                DocumentVersion.createPdf(document, nextVersionNo, fileName, key));

        List<DocumentVersion> updatedVersions = new ArrayList<>();
        updatedVersions.add(version);
        updatedVersions.addAll(existingVersions);

        return DocumentDetailResponse.from(document, updatedVersions);
    }

    public List<DocumentListResponse> list(Long userId) {
        Map<Long, DocumentVersion> latest = versions.findLatestByUserId(userId).stream()
                .collect(Collectors.toMap(v -> v.getDocument().getId(), v -> v));

        return documents.findAllByUser_IdOrderByIdDesc(userId).stream()
                .map(document -> DocumentListResponse.from(document, latest.get(document.getId())))
                .toList();
    }

    public DocumentDetailResponse detail(Long userId, Long id) {
        return DocumentDetailResponse.from(
                ownedDocument(userId, id),
                versions.findAllByDocument_IdOrderByVersionNoDesc(id));
    }

    public OriginalFile original(Long userId, Long id, Long versionId) {
        DocumentVersion version = versions.findByIdAndDocument_IdAndDocument_User_Id(versionId, id, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));

        if (!StringUtils.hasText(version.getS3Key())) {
            throw new ProofException(ErrorCode.NOT_FOUND, "저장된 원문이 없습니다.");
        }

        Resource resource = storage.read(version.getS3Key());
        if (!resource.exists() || !resource.isReadable()) {
            throw new ProofException(ErrorCode.NOT_FOUND, "저장된 원문을 찾을 수 없습니다.");
        }

        return new OriginalFile(version.getFileName(), version.getDocument().getDocType(), resource);
    }

    @Transactional
    public DocumentDetailResponse rename(Long userId, Long id, DocumentUpdateRequest request) {
        Document document = ownedDocument(userId, id);
        document.rename(request.title().strip());

        return DocumentDetailResponse.from(
                document, versions.findAllByDocument_IdOrderByVersionNoDesc(id));
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Document document = ownedDocument(userId, id);
        List<DocumentVersion> existingVersions = versions.findAllByDocument_IdOrderByVersionNoDesc(id);

        if (versions.countAnalysisReferences(id) != 0) {
            throw new ProofException(ErrorCode.CONFLICT, "분석에 사용된 자료는 삭제할 수 없습니다.");
        }

        List<String> keys = existingVersions.stream()
                .map(DocumentVersion::getS3Key)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();

        try {
            versions.deleteAll(existingVersions);
            versions.flush();
            documents.delete(document);
            documents.flush();
        } catch (DataIntegrityViolationException e) {
            throw new ProofException(ErrorCode.CONFLICT, "다른 데이터에서 참조 중인 자료는 삭제할 수 없습니다.");
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                keys.forEach(storage::delete);
            }
        });
    }

    private User owner(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new ProofException(ErrorCode.UNAUTHORIZED));
    }

    private Document ownedDocument(Long userId, Long id) {
        return documents.findByIdAndUser_Id(id, userId)
                .orElseThrow(() -> new ProofException(ErrorCode.NOT_FOUND));
    }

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

    public record OriginalFile(String fileName, DocType docType, Resource resource) {
    }
}