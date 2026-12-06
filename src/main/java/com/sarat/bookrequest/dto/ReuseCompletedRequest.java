package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Reuse a completed book for an open request: copy the source book's
 * link, generated book name and files, then complete the request
 * through the normal completion path.
 */
public record ReuseCompletedRequest(
        @NotNull(message = "sourceId is required") Long sourceId
) {
}
