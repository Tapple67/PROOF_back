package com.proof.experience.entity;

import com.proof.document.entity.DocumentVersion;
import com.proof.user.entity.User;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

// table: experience_spaces
/**
 * 경험 공간 — 자료에서 옮겨 온 경험을 마인드맵 노드로 저장 (분류 → 항목 → 세부 내용). 사용자가 바로 고칠 수 있음 (P05, P06, M03)
 * <p>ERD v8 · resources/db/schema.sql과 같은 구조 (ddl-auto=validate로 시작할 때 검사)
 */
@Entity
@Table(name = "experience_spaces")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExperienceSpace {

	/** 노드 ID (벡터 DB point id와 같음) */
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** 소유 회원 */
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	/** 상위 노드 (분류 노드는 NULL) */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_id")
	private ExperienceSpace parent;

	/** 노드 단계 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "node_type", nullable = false, length = 20)
	private NodeType nodeType;

	/** 자료 분류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "category", nullable = false, length = 20)
	private NodeCategory category;

	/** 세부 내용 종류 */
	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "field_type", length = 30)
	private NodeField fieldType;

	/** 노드 제목 (예: q-flow, 학력 · 자격증, 문제 해결 · PR #41) */
	@Column(name = "title", nullable = false, length = 200)
	private String title;

	/** 노드 내용 (예: 수집 API 설계 · 구현 (3인 팀 중 백엔드)) */
	@Column(name = "content", columnDefinition = "TEXT")
	private String content;

	/** 원본 자료 버전 (사용자가 직접 추가한 노드는 NULL) */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "version_id")
	private DocumentVersion version;

	/** 원본 위치 (예: README · PR #41, p.4~5) */
	@Column(name = "source_location", length = 200)
	private String sourceLocation;

	/** 같은 부모 안 표시 순서 */
	@Column(name = "sort_order", nullable = false)
	private Integer sortOrder = 0;

	/** 사용자가 고친 노드인지 (고친 내용은 다음 추천부터 반영) */
	@Column(name = "is_edited", nullable = false)
	private Boolean isEdited = false;

	/** 마지막 수정 일시 */
	@UpdateTimestamp
	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public static ExperienceSpace create(User user, ExperienceSpace parent, NodeType nodeType,
			NodeCategory category, NodeField fieldType, String title, String content,
			DocumentVersion version, String sourceLocation, int sortOrder) {
		ExperienceSpace experience = new ExperienceSpace();
		experience.user = Objects.requireNonNull(user);
		experience.parent = parent;
		experience.nodeType = Objects.requireNonNull(nodeType);
		experience.category = Objects.requireNonNull(category);
		experience.fieldType = fieldType;
		experience.title = title;
		experience.content = content;
		experience.version = version;
		experience.sourceLocation = sourceLocation;
		experience.sortOrder = sortOrder;
		return experience;
	}

	public void update(String title, String content, NodeField fieldType, DocumentVersion version,
			String sourceLocation, int sortOrder) {
		this.title = title;
		this.content = content;
		this.fieldType = fieldType;
		this.version = version;
		this.sourceLocation = sourceLocation;
		this.sortOrder = sortOrder;
		this.isEdited = true;
	}
}
