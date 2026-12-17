package com.proof.experience.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.proof.experience.entity.ExperienceSpace;
import com.proof.experience.entity.NodeCategory;
import com.proof.experience.entity.NodeType;
import com.proof.user.entity.User;

import jakarta.persistence.LockModeType;

// table: experience_spaces
public interface ExperienceSpaceRepository extends JpaRepository<ExperienceSpace, Long> {

    List<ExperienceSpace> findAllByUser_IdOrderBySortOrderAscIdAsc(Long userId);

    Optional<ExperienceSpace> findFirstByUser_IdAndNodeTypeAndCategoryOrderById(
            Long userId, NodeType nodeType, NodeCategory category);

    List<ExperienceSpace> findAllByParent_Id(Long parentId);

    // 같은 회원의 저장이 겹쳐 분류나 항목이 두 번 생기지 않게 차례로 처리한다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :userId")
    Optional<User> findOwnerForUpdate(@Param("userId") Long userId);

    // 자료를 지우거나 다시 가져오기 전에 그 자료에서 나온 경험을 지운다. 하위 노드는 DB가 함께 지운다.
    @Modifying
    @Query("""
            delete from ExperienceSpace e
            where e.version.id in (select v.id from DocumentVersion v where v.document.id = :documentId)
            """)
    void deleteAllByDocumentId(@Param("documentId") Long documentId);
}
