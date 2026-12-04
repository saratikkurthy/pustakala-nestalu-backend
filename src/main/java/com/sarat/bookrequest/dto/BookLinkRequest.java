package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.Size;

/**
 * Set (or clear, with null/blank) the book link of a request. Used by
 * the Update Progress popup, e.g. after uploading the finished PDF to
 * Cloudinary from the browser.
 */
public record BookLinkRequest(
        @Size(max = 1000, message = "bookLink must be at most 1000 characters")
        String bookLink
) {
}
