package com.sarat.bookrequest.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * A dated note on a book request — from the admin or a reply from the
 * requesting user (two-way conversation thread). requestId is a plain
 * column (not a foreign key). author is "ADMIN" or "USER"; rows that
 * predate user replies are all admin notes, hence the DB default.
 */
@Entity
@Table(name = "request_notes")
public class RequestNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long requestId;

    // columnDefinition carries a DB default so Hibernate can add this
    // NOT NULL column to a table that already has rows.
    @Column(nullable = false, length = 20,
            columnDefinition = "varchar(20) not null default 'ADMIN'")
    private String author = "ADMIN";

    @Column(nullable = false, length = 150)
    private String authorName;

    @Column(nullable = false, length = 2000)
    private String text;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected RequestNote() {
        // JPA
    }

    public RequestNote(Long requestId, String authorName, String text) {
        this(requestId, "ADMIN", authorName, text);
    }

    public RequestNote(Long requestId, String author, String authorName, String text) {
        this.requestId = requestId;
        this.author = author;
        this.authorName = authorName;
        this.text = text;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public Long getRequestId() {
        return requestId;
    }

    public void setRequestId(Long requestId) {
        this.requestId = requestId;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getAuthorName() {
        return authorName;
    }

    public void setAuthorName(String authorName) {
        this.authorName = authorName;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
