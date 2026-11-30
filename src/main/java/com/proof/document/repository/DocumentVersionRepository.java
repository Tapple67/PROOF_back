package com.proof.document.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.document.entity.DocumentVersion;

// table: document_versions
public interface DocumentVersionRepository extends JpaRepository<DocumentVersion, Long> {

}
