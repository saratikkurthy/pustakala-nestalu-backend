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
 * One file/link attached to a book request (e.g. "Part 1", "Part 2"
 * of a large book, or a PDF uploaded to Cloudinary). requestId is a
 * plain column (not a foreign key), like RequestNote. The legacy
 * single bookLink on BookRequest is untouched and keeps working.
 */
@Entity
@Table(name = "book_files")
public class BookFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long requestId;

    @Column(nullable = false, length = 150)
    private String label;

    @Column(nullable = false, length = 1000)
    private String url;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected BookFile() {
        // JPA
    }

    public BookFile(Long requestId, String label, String url) {
        this.requestId = requestId;
        this.label = label;
        this.url = url;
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

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
