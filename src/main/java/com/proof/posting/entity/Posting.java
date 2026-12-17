package com.proof.posting.entity;

import com.proof.company.entity.Company;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 채용공고. 기업 직접 등록(C03) 또는 고용24 수집(P09, P10).
 * <p>PostgreSQL 테이블 정의는 resources/db/pgSchema.sql에 있다.
 */
@Entity
@Table(name = "postings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Posting {

    /** 공고 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 플랫폼 가입 기업. 수집 공고는 NULL일 수 있다. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id")
    private Company company;

    /** 표시용 기업·기관명 */
    @Column(name = "org_name", nullable = false, length = 100)
    private String orgName;

    /** 등록 경로 */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "collect_source", nullable = false, length = 20)
    private CollectSource collectSource = CollectSource.MANUAL;

    /** 수집 API 원본 공고 ID */
    @Column(name = "external_id", length = 100)
    private String externalId;

    /** 공고명 */
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    /** 직무 (예: 백엔드) */
    @Column(name = "job_category", length = 50)
    private String jobCategory;

    /** 경력 (예: 신입) */
    @Column(name = "career_level", length = 20)
    private String careerLevel;

    /** 고용 형태 (예: 정규직) */
    @Column(name = "employment_type", length = 20)
    private String employmentType;

    /** 근무지 (예: 서울 성수) */
    @Column(name = "location", length = 100)
    private String location;

    /** 핵심 기술 키워드 (예: Spring Boot, JPA, Docker) */
    @Column(name = "keywords", length = 500)
    private String keywords;

    /** 공고 본문. 파일만 첨부한 공고는 추출 전까지 NULL일 수 있다. */
    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /** 공고 원본 파일의 저장 키 */
    @Column(name = "original_file_key", length = 500)
    private String originalFileKey;

    /** 업로드한 원본 파일명 */
    @Column(name = "original_file_name", length = 255)
    private String originalFileName;

    /** 원본 파일의 콘텐츠 타입 (예: application/pdf) */
    @Column(name = "original_file_content_type", length = 100)
    private String originalFileContentType;

    /** 원문·공식 접수처 링크 */
    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    /** 마감 일시 (D-day, 마감 알림) */
    @Column(name = "close_at")
    private LocalDateTime closeAt;

    /** 현재 공고 버전 */
    @Column(name = "current_version", nullable = false)
    private Integer currentVersion = 1;

    /** 게시 상태 */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private PostingStatus status = PostingStatus.DRAFT;

    /** 현재 버전의 AI 요건 분석 상태. 분석을 요청한 적 없으면 NULL이다. */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "analysis_status", length = 20)
    private PostingAnalysisStatus analysisStatus;

    /** 등록·수집 일시 */
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}