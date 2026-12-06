package com.sarat.bookrequest.dto;

/**
 * A book whose current phase is 100% done and can move to the next
 * phase: OCR books with every page OCR'd advance to Translation,
 * Translation books with every page translated advance to PDF
 * Generation. percent is the phase completion (may exceed 100 when
 * the admin entered more pages than requested).
 */
public record AdvanceSuggestionResponse(
        Long id,
        String title,
        String fromStatus,
        String toStatus,
        int percent
) {
}
