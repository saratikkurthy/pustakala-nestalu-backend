package com.sarat.bookrequest.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "book_requests")
public class BookRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Column(nullable = false, length = 150)
    private String personName;

    @Column(nullable = false, length = 200)
    private String email;

    @Column(nullable = false, length = 300)
    private String bookTitle;

    @Column(nullable = false)
    private LocalDateTime requestDate;

    private Integer pagesRequested;

    @Column(nullable = false)
    private int pagesDelivered = 0;

    // Pages put through OCR so far. columnDefinition carries a DB
    // default so Hibernate can add this NOT NULL column to a table
    // that already has rows.
    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int pagesOcr = 0;

    // Pages translated so far (same DB-default reasoning as pagesOcr).
    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int pagesTranslated = 0;

    @Column(length = 1000)
    private String bookLink;

    @Column(length = 2000)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RequestStatus status = RequestStatus.NEW;

    // columnDefinition carries a DB default so Hibernate can add this
    // NOT NULL column to a table that already has rows.
    @Column(nullable = false, columnDefinition = "boolean not null default false")
    private boolean priority = false;

    private LocalDateTime completedDate;

    private LocalDateTime dueDate;

    @Column(length = 1000)
    private String coverImageUrl;

    @Column(length = 80)
    private String category;

    @Column(length = 80)
    private String language;

    // Name of the generated output book/file for this request, assigned
    // by the admin (usually at completion) so the right generated book
    // can be tracked and shared with the right user.
    @Column(length = 255)
    private String generatedBookName;

    // When this request was merged into another request for the same
    // book, the id of that primary request. Merged secondaries leave
    // the work queue and complete automatically with the primary.
    private Long mergedIntoId;

    // Staff member (ADMIN or HELPER user id) this book is assigned to
    // for scanning/OCR work. Plain column (not a foreign key), null =
    // unassigned.
    private Long assigneeId;

    @Column(nullable = false, columnDefinition = "boolean not null default false")
    private boolean deleted;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    protected BookRequest() {
        // JPA
    }

    public BookRequest(AppUser user, String personName, String email, String bookTitle,
                       Integer pagesRequested, String bookLink, String notes) {
        this.user = user;
        this.personName = personName;
        this.email = email;
        this.bookTitle = bookTitle;
        this.pagesRequested = pagesRequested;
        this.bookLink = bookLink;
        this.notes = notes;
        this.status = RequestStatus.NEW;
        this.pagesDelivered = 0;
        this.pagesOcr = 0;
        this.pagesTranslated = 0;
        this.requestDate = LocalDateTime.now();
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
        if (requestDate == null) {
            requestDate = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public AppUser getUser() {
        return user;
    }

    /** Reassign ownership of this request to another user (admin
     *  reassign feature — books loaded under a placeholder user are
     *  moved to the real user once their account exists). */
    public void setUser(AppUser user) {
        this.user = user;
    }

    public String getPersonName() {
        return personName;
    }

    public String getEmail() {
        return email;
    }

    public String getBookTitle() {
        return bookTitle;
    }

    public void setPersonName(String personName) {
        this.personName = personName;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setBookTitle(String bookTitle) {
        this.bookTitle = bookTitle;
    }

    public void setPagesRequested(Integer pagesRequested) {
        this.pagesRequested = pagesRequested;
    }

    public void setBookLink(String bookLink) {
        this.bookLink = bookLink;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public LocalDateTime getRequestDate() {
        return requestDate;
    }

    public void setRequestDate(LocalDateTime requestDate) {
        this.requestDate = requestDate;
    }

    public Integer getPagesRequested() {
        return pagesRequested;
    }

    public int getPagesDelivered() {
        return pagesDelivered;
    }

    public void setPagesDelivered(int pagesDelivered) {
        this.pagesDelivered = pagesDelivered;
    }

    public int getPagesOcr() {
        return pagesOcr;
    }

    public void setPagesOcr(int pagesOcr) {
        this.pagesOcr = pagesOcr;
    }

    public int getPagesTranslated() {
        return pagesTranslated;
    }

    public void setPagesTranslated(int pagesTranslated) {
        this.pagesTranslated = pagesTranslated;
    }

    public String getBookLink() {
        return bookLink;
    }

    public String getNotes() {
        return notes;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public void setStatus(RequestStatus status) {
        this.status = status;
    }

    public boolean isPriority() {
        return priority;
    }

    public void setPriority(boolean priority) {
        this.priority = priority;
    }

    public LocalDateTime getCompletedDate() {
        return completedDate;
    }

    public void setCompletedDate(LocalDateTime completedDate) {
        this.completedDate = completedDate;
    }

    public LocalDateTime getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDateTime dueDate) {
        this.dueDate = dueDate;
    }

    public String getCoverImageUrl() {
        return coverImageUrl;
    }

    public void setCoverImageUrl(String coverImageUrl) {
        this.coverImageUrl = coverImageUrl;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getGeneratedBookName() {
        return generatedBookName;
    }

    public void setGeneratedBookName(String generatedBookName) {
        this.generatedBookName = generatedBookName;
    }

    public Long getMergedIntoId() {
        return mergedIntoId;
    }

    public void setMergedIntoId(Long mergedIntoId) {
        this.mergedIntoId = mergedIntoId;
    }

    public Long getAssigneeId() {
        return assigneeId;
    }

    public void setAssigneeId(Long assigneeId) {
        this.assigneeId = assigneeId;
    }

    public boolean isDeleted() {
        return deleted;
    }

    public void setDeleted(boolean deleted) {
        this.deleted = deleted;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
