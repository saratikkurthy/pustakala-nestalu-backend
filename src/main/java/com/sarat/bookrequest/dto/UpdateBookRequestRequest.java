package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Admin editing an existing book request (full update of editable fields). */
public record UpdateBookRequestRequest(
        @NotBlank(message = "personName is required")
        @Size(max = 150, message = "personName must be at most 150 characters") String personName,
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address") String email,
        @NotBlank(message = "bookTitle is required")
        @Size(max = 300, message = "bookTitle must be at most 300 characters") String bookTitle,
        @Min(value = 1, message = "pagesRequested must be at least 1") Integer pagesRequested,
        @Min(value = 0, message = "pagesDelivered cannot be negative") Integer pagesDelivered,
        @Size(max = 1000, message = "bookLink must be at most 1000 characters") String bookLink,
        @Size(max = 2000, message = "notes must be at most 2000 characters") String notes,
        LocalDate requestDate,
        RequestStatus status,
        LocalDate completedDate,
        Boolean priority,
        LocalDate dueDate,
        @Size(max = 1000, message = "coverImageUrl must be at most 1000 characters") String coverImageUrl,
        @Size(max = 80, message = "category must be at most 80 characters") String category,
        @Size(max = 80, message = "language must be at most 80 characters") String language,
        @Size(max = 255, message = "generatedBookName must be at most 255 characters") String generatedBookName,
        Long assigneeId,
        @Min(value = 0, message = "pagesOcr cannot be negative") Integer pagesOcr,
        @Min(value = 0, message = "pagesTranslated cannot be negative") Integer pagesTranslated
) {
    /** Pre-pagesOcr/pagesTranslated signature kept for existing call sites. */
    public UpdateBookRequestRequest(String personName, String email, String bookTitle,
                                    Integer pagesRequested, Integer pagesDelivered,
                                    String bookLink, String notes, LocalDate requestDate,
                                    RequestStatus status, LocalDate completedDate,
                                    Boolean priority, LocalDate dueDate,
                                    String coverImageUrl, String category, String language,
                                    String generatedBookName, Long assigneeId) {
        this(personName, email, bookTitle, pagesRequested, pagesDelivered, bookLink,
                notes, requestDate, status, completedDate, priority, dueDate,
                coverImageUrl, category, language, generatedBookName, assigneeId,
                null, null);
    }

    /** Pre-assigneeId signature kept for existing call sites. */
    public UpdateBookRequestRequest(String personName, String email, String bookTitle,
                                    Integer pagesRequested, Integer pagesDelivered,
                                    String bookLink, String notes, LocalDate requestDate,
                                    RequestStatus status, LocalDate completedDate,
                                    Boolean priority, LocalDate dueDate,
                                    String coverImageUrl, String category, String language,
                                    String generatedBookName) {
        this(personName, email, bookTitle, pagesRequested, pagesDelivered, bookLink,
                notes, requestDate, status, completedDate, priority, dueDate,
                coverImageUrl, category, language, generatedBookName, null,
                null, null);
    }

    /** Pre-generatedBookName signature kept for existing call sites. */
    public UpdateBookRequestRequest(String personName, String email, String bookTitle,
                                    Integer pagesRequested, Integer pagesDelivered,
                                    String bookLink, String notes, LocalDate requestDate,
                                    RequestStatus status, LocalDate completedDate,
                                    Boolean priority, LocalDate dueDate,
                                    String coverImageUrl, String category, String language) {
        this(personName, email, bookTitle, pagesRequested, pagesDelivered, bookLink,
                notes, requestDate, status, completedDate, priority, dueDate,
                coverImageUrl, category, language, null, null, null, null);
    }

    /** Pre-language signature kept for existing call sites. */
    public UpdateBookRequestRequest(String personName, String email, String bookTitle,
                                    Integer pagesRequested, Integer pagesDelivered,
                                    String bookLink, String notes, LocalDate requestDate,
                                    RequestStatus status, LocalDate completedDate,
                                    Boolean priority, LocalDate dueDate,
                                    String coverImageUrl, String category) {
        this(personName, email, bookTitle, pagesRequested, pagesDelivered, bookLink,
                notes, requestDate, status, completedDate, priority, dueDate,
                coverImageUrl, category, null, null, null, null, null);
    }
}
