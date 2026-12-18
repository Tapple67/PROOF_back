package com.proof.document.repository;

import com.proof.document.entity.Chunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChunkRepository extends JpaRepository<Chunk, Long> {

    // 자료를 지울 때 그 자료의 모든 버전에서 나눈 문단 조각을 지운다.
    @Modifying
    @Query(value = """
            DELETE FROM chunks
            WHERE version_id IN (SELECT id FROM document_versions WHERE document_id = :documentId)
            """, nativeQuery = true)
    void deleteAllByDocumentId(@Param("documentId") Long documentId);
}