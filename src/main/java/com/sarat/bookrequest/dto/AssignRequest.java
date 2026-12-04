package com.sarat.bookrequest.dto;

/**
 * Assign a book request to a staff member (ADMIN or HELPER user id),
 * or clear the assignment with null.
 */
public record AssignRequest(
        Long assigneeId
) {
}
