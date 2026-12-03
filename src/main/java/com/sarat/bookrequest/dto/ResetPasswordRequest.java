package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "newPassword is required")
        @Size(min = 6, message = "newPassword must be at least 6 characters") String newPassword
) {
}
