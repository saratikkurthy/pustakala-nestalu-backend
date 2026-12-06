package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Advance books whose current phase is 100% done to their next phase
 * (OCR → Translation, Translation → PDF Generation). The server
 * computes each book's target phase; books that are not eligible
 * (or unknown ids) are skipped.
 */
public record AdvanceRequest(
        @NotEmpty(message = "ids must not be empty") List<Long> ids
) {
}
