package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Admin edit of an existing user. loginId is immutable and therefore
 * not part of this payload. email is optional: null/blank clears it,
 * a present value must look like an email address (checked in the
 * service, like the CSV import). role is optional: null keeps the
 * current role.
 */
public record UpdateUserRequest(
        @NotBlank(message = "displayName is required")
        @Size(max = 150, message = "displayName must be at most 150 characters")
        String displayName,
        @Size(max = 200, message = "email must be at most 200 characters")
        String email,
        Role role
) {
}
