package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Attach a file/link to a book request. Label is optional (defaults
 * to "File"); url is required (e.g. a Cloudinary PDF URL uploaded
 * from the browser, or any external link).
 */
public record CreateBookFileRequest(
        @Size(max = 150, message = "label must be at most 150 characters")
        String label,
        @NotBlank(message = "url is required")
        @Size(max = 1000, message = "url must be at most 1000 characters")
        String url
) {
}
