package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Move every (non-deleted) book request of one user to another user —
 * the placeholder-cleanup path: books were loaded under a stand-in
 * account and are handed over once the real user is created.
 */
public record ReassignAllRequest(
        @NotNull(message = "fromUserId is required") Long fromUserId,
        @NotNull(message = "toUserId is required") Long toUserId
) {
}
