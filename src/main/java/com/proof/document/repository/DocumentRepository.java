package com.proof.document.repository;

import com.proof.document.entity.DocType;
import com.proof.document.entity.Document;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentRepository extends JpaRepository<Document, Long> {

    Optional<Document> findByIdAndUser_Id(Long id, Long userId);

    List<Document> findAllByUser_IdOrderByIdDesc(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Document d where d.id = :id and d.user.id = :userId")
    Optional<Document> findOwnedDocumentForUpdate(
            @Param("id") Long id,
            @Param("userId") Long userId);

    // 로그인한 사용자의 자료를 종류별로 최신 등록순으로 조회한다.
    List<Document> findAllByUser_IdAndDocTypeOrderByIdDesc(Long userId, DocType docType);
}