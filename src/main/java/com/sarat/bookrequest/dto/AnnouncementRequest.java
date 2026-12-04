package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Admin announcement email sent to every enabled user. */
public record AnnouncementRequest(
        @NotBlank(message = "subject is required")
        @Size(max = 200, message = "subject must be at most 200 characters") String subject,

        @NotBlank(message = "body is required")
        @Size(max = 10000, message = "body must be at most 10000 characters") String body
) {
}
