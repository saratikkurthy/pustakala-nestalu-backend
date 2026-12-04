package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Self-service password reset: the raw token from the emailed link
 * plus the new password. Same minimum-length rule as change-password.
 */
public record PasswordResetConfirmRequest(
        @NotBlank(message = "token is required") String token,
        @NotBlank(message = "newPassword is required")
        @Size(min = 6, message = "newPassword must be at least 6 characters") String newPassword
) {
}
