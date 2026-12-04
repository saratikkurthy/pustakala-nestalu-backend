package com.sarat.bookrequest.dto;

/** Counts of what a backup restore created/updated (merge semantics:
 *  existing data is never deleted; passwords are never restored). */
public record RestoreResultResponse(
        int usersCreated,
        int usersUpdated,
        int requestsCreated,
        int requestsUpdated,
        int notes,
        int events,
        int notifications
) {
}
