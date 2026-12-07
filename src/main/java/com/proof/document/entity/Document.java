package com.proof.document.entity;

import com.proof.posting.entity.Posting;
import com.proof.user.entity.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// table: documents
/**
 * 내 자료 — 이력서·자기소개서·포트폴리오·GitHub 저장소·증빙 (P03)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Document {

	/** 자료 ID */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 소유 회원 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	/** 공고별 자기소개서일 때 대상 공고 (P11 '모노랩스 신입 백엔드 개발자') */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "posting_id")
	private Posting posting;

	/** 자료 이름 (예: 김서윤_이력서, q-flow) */
	@Column(name = "title", nullable = false, length = 200)
	private String title;

	/** 자료 종류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "doc_type", nullable = false, length = 30)
	private DocType docType;

	/** 등록 일시 */
	@CreationTimestamp
	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	public static Document create(User user, String title, DocType docType) {
		Document document = new Document();
		document.user = Objects.requireNonNull(user);
		document.title = title;
		document.docType = Objects.requireNonNull(docType);
		return document;
	}

	public void rename(String title) {
		this.title = title;
	}
}
