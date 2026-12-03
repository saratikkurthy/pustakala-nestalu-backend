package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.RequestEvent;

import java.time.LocalDateTime;

/** One recent update on the caller's own book requests. */
public record UserUpdateResponse(
        String bookTitle,
        String eventType,
        String description,
        LocalDateTime createdAt
) {
    public static UserUpdateResponse from(RequestEvent event) {
        return new UserUpdateResponse(
                event.getBookTitle(),
                event.getEventType(),
                event.getDescription(),
                event.getCreatedAt());
    }
}
