package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Admin merge of duplicate requests for the same book: the listed
 * requests become secondaries of the primary and complete
 * automatically when the primary is completed.
 */
public record MergeRequestsRequest(
        @NotNull(message = "primaryId is required")
        Long primaryId,
        @NotEmpty(message = "mergedIds must not be empty")
        List<Long> mergedIds
) {
}
