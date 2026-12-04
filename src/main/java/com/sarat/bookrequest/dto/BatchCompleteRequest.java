package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Complete many books at once, all sharing one book link and/or one
 * generated book name (e.g. one PDF covering several requests).
 * Blank bookLink / generatedBookName leave the existing values as-is.
 * Already-completed books are returned unchanged.
 */
public record BatchCompleteRequest(
        @NotEmpty(message = "ids must not be empty") List<Long> ids,
        @Size(max = 1000, message = "bookLink must be at most 1000 characters") String bookLink,
        @Size(max = 255, message = "generatedBookName must be at most 255 characters")
        String generatedBookName
) {
}
