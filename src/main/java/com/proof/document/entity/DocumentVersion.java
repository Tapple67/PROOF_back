package com.proof.document.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "document_versions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(name = "version_no", nullable = false)
    private Integer versionNo;

    @Column(name = "file_name", length = 255)
    private String fileName;

    @Column(name = "s3_key", length = 500)
    private String s3Key;

    @Column(name = "repo_url", length = 500)
    private String repoUrl;

    @Column(name = "commit_sha", length = 40)
    private String commitSha;

    @Column(name = "page_count")
    private Integer pageCount;

    // 추출한 자기소개서 원문만 저장하고 다른 문서 유형은 비워 둔다.
    @Column(name = "extracted_cover_letter_text", columnDefinition = "TEXT")
    private String extractedCoverLetterText;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "parse_status", nullable = false, length = 20)
    private ParseStatus parseStatus = ParseStatus.PENDING;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "embedding", columnDefinition = "JSON")
    private List<Float> embedding;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public static DocumentVersion createCoverLetter(Document document, int versionNo) {
        if (document.getDocType() != DocType.COVER_LETTER || versionNo < 1) {
            throw new IllegalArgumentException("올바르지 않은 자기소개서 버전입니다.");
        }

        DocumentVersion version = new DocumentVersion();
        version.document = document;
        version.versionNo = versionNo;
        return version;
    }

    public static DocumentVersion createPdf(
            Document document, int versionNo, String fileName, String storageKey) {
        if (document.getDocType() != DocType.RESUME
                && document.getDocType() != DocType.PORTFOLIO) {
            throw new IllegalArgumentException("PDF 자료 종류는 이력서 또는 포트폴리오여야 합니다.");
        }

        return create(document, versionNo, fileName, storageKey);
    }

    public static DocumentVersion createGithub(
            Document document, int versionNo, String fileName,
            String storageKey, String repoUrl, String commitSha) {
        if (document.getDocType() != DocType.GITHUB) {
            throw new IllegalArgumentException("GitHub 자료 버전은 GitHub 문서에만 연결할 수 있습니다.");
        }

        DocumentVersion version = create(document, versionNo, fileName, storageKey);
        version.repoUrl = Objects.requireNonNull(repoUrl);
        version.commitSha = commitSha;
        return version;
    }

    private static DocumentVersion create(
            Document document, int versionNo, String fileName, String storageKey) {
        if (versionNo < 1) {
            throw new IllegalArgumentException("자료 버전 번호는 1 이상이어야 합니다.");
        }

        DocumentVersion version = new DocumentVersion();
        version.document = document;
        version.versionNo = versionNo;
        version.fileName = Objects.requireNonNull(fileName);
        version.s3Key = Objects.requireNonNull(storageKey);
        return version;
    }
}