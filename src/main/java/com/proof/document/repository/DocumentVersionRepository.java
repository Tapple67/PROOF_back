package com.proof.document.repository;

import com.proof.document.entity.DocumentVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentVersionRepository extends JpaRepository<DocumentVersion, Long> {
    List<DocumentVersion> findAllByDocument_IdOrderByVersionNoDesc(Long documentId);

    Optional<DocumentVersion> findByIdAndDocument_IdAndDocument_User_Id(
            Long id, Long documentId, Long userId);

    boolean existsByIdAndDocument_IdAndDocument_User_Id(Long id, Long documentId, Long userId);

    @Query("""
            select v from DocumentVersion v where v.document.user.id = :userId
            and v.versionNo = (select max(v2.versionNo) from DocumentVersion v2 where v2.document = v.document)
            """)
    List<DocumentVersion> findLatestByUserId(@Param("userId") Long userId);

    @Query(value = """
            select count(*) from analyses a
            join document_versions v
              on cast(a.version_ids as jsonb) @> jsonb_build_array(v.id)
            where v.document_id = :documentId
            """, nativeQuery = true)
    long countAnalysisReferences(@Param("documentId") Long documentId);
}