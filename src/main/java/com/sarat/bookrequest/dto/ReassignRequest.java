package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Reassign one book request to a different owner (the user whose
 * "My Requests" list it belongs to). Used when the admin loaded books
 * under a placeholder user because the real user's account did not
 * exist yet. This is ownership, not the staff assigneeId.
 */
public record ReassignRequest(
        @NotNull(message = "userId is required") Long userId
) {
}
