package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestEvent;

import java.time.LocalDateTime;

/**
 * One entry in the global admin activity feed. bookTitle is the
 * request's current title (looked up in batch); it falls back to the
 * title stored on the event if the request no longer exists.
 */
public record ActivityEventResponse(
        Long id,
        Long requestId,
        String bookTitle,
        String type,
        String description,
        LocalDateTime createdAt
) {
    public static ActivityEventResponse from(RequestEvent event, String currentBookTitle) {
        return new ActivityEventResponse(
                event.getId(),
                event.getRequestId(),
                currentBookTitle != null ? currentBookTitle : event.getBookTitle(),
                event.getEventType(),
                event.getDescription(),
                event.getCreatedAt());
    }
}
