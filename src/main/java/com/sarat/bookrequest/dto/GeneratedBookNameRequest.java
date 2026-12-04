package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Size;

/**
 * Set (or clear, with null/blank) the generated book name of a request.
 * The generated book name is the name of the output book/file the admin
 * produced for this request.
 */
public record GeneratedBookNameRequest(
        @Size(max = 255, message = "generatedBookName must be at most 255 characters")
        String generatedBookName
) {
}
