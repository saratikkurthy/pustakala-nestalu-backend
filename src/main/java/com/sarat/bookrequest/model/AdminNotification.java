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
 * One entry in the admin notification inbox: something a user did that
 * the admin should review (new request, note reply, edit, cancellation).
 * requestId is a plain column (not a foreign key) so notifications
 * survive request deletion, like request_events.
 */
@Entity
@Table(name = "admin_notifications")
public class AdminNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String type;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(nullable = false)
    private Long requestId;

    @Column(nullable = false, length = 300)
    private String bookTitle;

    @Column(nullable = false, length = 150)
    private String actorName;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // columnDefinition carries a DB default so Hibernate can add this
    // NOT NULL column safely (house pattern for boolean columns).
    @Column(nullable = false,
            columnDefinition = "boolean not null default false")
    private boolean readFlag = false;

    protected AdminNotification() {
        // JPA
    }

    public AdminNotification(String type, String message, Long requestId,
                             String bookTitle, String actorName) {
        this.type = type;
        this.message = message;
        this.requestId = requestId;
        this.bookTitle = bookTitle;
        this.actorName = actorName;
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

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Long getRequestId() {
        return requestId;
    }

    public void setRequestId(Long requestId) {
        this.requestId = requestId;
    }

    public String getBookTitle() {
        return bookTitle;
    }

    public void setBookTitle(String bookTitle) {
        this.bookTitle = bookTitle;
    }

    public String getActorName() {
        return actorName;
    }

    public void setActorName(String actorName) {
        this.actorName = actorName;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public boolean isReadFlag() {
        return readFlag;
    }

    public void setReadFlag(boolean readFlag) {
        this.readFlag = readFlag;
    }
}
