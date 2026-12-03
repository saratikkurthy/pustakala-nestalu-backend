package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.AdminNotification;

import java.time.LocalDateTime;

/** One entry in the admin notification inbox. */
public record AdminNotificationResponse(
        Long id,
        String type,
        String message,
        Long requestId,
        String bookTitle,
        String actorName,
        LocalDateTime createdAt,
        boolean read
) {
    public static AdminNotificationResponse from(AdminNotification notification) {
        return new AdminNotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getMessage(),
                notification.getRequestId(),
                notification.getBookTitle(),
                notification.getActorName(),
                notification.getCreatedAt(),
                notification.isReadFlag());
    }
}
