package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * Reassign many book requests to a different owner at once. Unknown
 * ids and books already owned by the target user are skipped.
 */
public record BulkReassignRequest(
        @NotEmpty(message = "ids must not be empty") List<Long> ids,
        @NotNull(message = "userId is required") Long userId
) {
}
