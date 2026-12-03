package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestEvent;

import java.time.LocalDateTime;

/** One activity-history entry for a book request. */
public record RequestEventResponse(
        Long id,
        String eventType,
        String description,
        LocalDateTime createdAt
) {
    public static RequestEventResponse from(RequestEvent event) {
        return new RequestEventResponse(
                event.getId(),
                event.getEventType(),
                event.getDescription(),
                event.getCreatedAt());
    }
}
