package com.proof.document.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "chunks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Chunk {

    /** 문단 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 소속 자료 버전 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "version_id", nullable = false)
    private DocumentVersion version;

    /** 자료 버전 안에서의 문단 순번 */
    @Column(name = "chunk_index", nullable = false)
    private Integer chunkIndex;

    /** 문단 원문 */
    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    /** PDF 페이지 번호 */
    @Column(name = "page_no")
    private Integer pageNo;

    /** GitHub 출처 경로 (예: README.md) */
    @Column(name = "source_path", length = 500)
    private String sourcePath;
}