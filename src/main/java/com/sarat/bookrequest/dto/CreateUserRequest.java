package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank(message = "loginId is required")
        @Size(max = 100, message = "loginId must be at most 100 characters") String loginId,
        @NotBlank(message = "displayName is required")
        @Size(max = 150, message = "displayName must be at most 150 characters") String displayName,
        @NotBlank(message = "email is required")
        @Email(message = "email must be a valid email address") String email,
        @NotBlank(message = "defaultPassword is required")
        @Size(min = 6, message = "defaultPassword must be at least 6 characters") String defaultPassword,
        Role role
) {
    /** Pre-role signature kept for existing call sites (defaults to USER). */
    public CreateUserRequest(String loginId, String displayName, String email,
                             String defaultPassword) {
        this(loginId, displayName, email, defaultPassword, null);
    }
}
