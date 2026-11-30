package com.proof.document.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.proof.document.entity.Document;

// table: documents
public interface DocumentRepository extends JpaRepository<Document, Long> {

}
