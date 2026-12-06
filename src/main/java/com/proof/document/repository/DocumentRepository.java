package com.proof.document.repository;

import com.proof.document.entity.Document;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, Long> {
	Optional<Document> findByIdAndUser_Id(Long id, Long userId);

	List<Document> findAllByUser_IdOrderByIdDesc(Long userId);
}
