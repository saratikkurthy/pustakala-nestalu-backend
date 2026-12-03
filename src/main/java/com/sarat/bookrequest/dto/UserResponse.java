package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.AppUser;

import java.time.LocalDateTime;

/** Admin view of a user. Never contains the password hash. */
public record UserResponse(
        Long id,
        String loginId,
        String displayName,
        String email,
        String role,
        boolean enabled,
        boolean mustChangePassword,
        LocalDateTime createdAt
) {
    public static UserResponse from(AppUser user) {
        return new UserResponse(
                user.getId(),
                user.getLoginId(),
                user.getDisplayName(),
                user.getEmail(),
                user.getRole().name(),
                user.isEnabled(),
                user.isMustChangePassword(),
                user.getCreatedAt()
        );
    }
}
