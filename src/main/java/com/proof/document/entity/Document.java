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

@Entity
@Table(name = "documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Document {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 자료 소유자 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    /** 공고별 자소서가 연결된 대상 공고 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "posting_id")
    private Posting posting;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "doc_type", nullable = false, length = 30)
    private DocType docType;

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

    public static Document createCoverLetter(User user, String title, Posting posting) {
        Document document = create(user, title, DocType.COVER_LETTER);
        document.posting = Objects.requireNonNull(posting);
        return document;
    }

    public void rename(String title) {
        this.title = title;
    }
}