package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Self-service "forgot password" request. The identifier may be the
 * user's login ID or their email address. The endpoint always answers
 * with the same generic message so accounts cannot be enumerated.
 */
public record ForgotPasswordRequest(
        @NotBlank(message = "identifier is required") String identifier
) {
}
