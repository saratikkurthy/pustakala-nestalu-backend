package com.sarat.bookrequest.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A suggested group of open requests that look like duplicates of the
 * same book (fuzzy title match). Requests are oldest first, so the
 * first entry is the natural merge primary.
 */
public record MergeSuggestionResponse(
        String representativeTitle,
        List<Item> requests
) {

    /** One request inside a suggestion group. */
    public record Item(
            Long id,
            String bookTitle,
            String requesterLoginId,
            String status,
            LocalDateTime requestDate
    ) {
    }
}
