package com.sarat.bookrequest.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A user editing their own profile. email is optional: null/blank
 * clears it, a present value must look like an email address
 * (checked in the service, like the admin user edit).
 */
public record UpdateProfileRequest(
        @NotBlank(message = "displayName is required")
        @Size(max = 150, message = "displayName must be at most 150 characters")
        String displayName,
        @Size(max = 200, message = "email must be at most 200 characters")
        String email
) {
}
