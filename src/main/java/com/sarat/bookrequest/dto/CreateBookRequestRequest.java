package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateBookRequestRequest(
        @NotBlank(message = "personName is required")
        @Size(max = 150, message = "personName must be at most 150 characters") String personName,
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address") String email,
        @NotBlank(message = "bookTitle is required")
        @Size(max = 300, message = "bookTitle must be at most 300 characters") String bookTitle,
        @Min(value = 1, message = "pagesRequested must be at least 1") Integer pagesRequested,
        @Size(max = 1000, message = "bookLink must be at most 1000 characters") String bookLink,
        @Size(max = 2000, message = "notes must be at most 2000 characters") String notes,
        Boolean force,
        @Size(max = 80, message = "language must be at most 80 characters") String language
) {
    /** Pre-language signature kept for existing call sites. */
    public CreateBookRequestRequest(String personName, String email, String bookTitle,
                                    Integer pagesRequested, String bookLink, String notes,
                                    Boolean force) {
        this(personName, email, bookTitle, pagesRequested, bookLink, notes, force, null);
    }
}
