package com.sarat.bookrequest.dto;

/**
 * Outcome of a bulk / transfer-all reassignment: how many books
 * changed owner and how many were skipped (unknown id, or already
 * owned by the target user).
 */
public record ReassignResultResponse(
        int moved,
        int skipped
) {
}
