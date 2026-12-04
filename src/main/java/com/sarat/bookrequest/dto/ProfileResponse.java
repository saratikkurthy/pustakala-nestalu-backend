package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.AppUser;

/** The logged-in user's own profile. Never contains the password hash. */
public record ProfileResponse(
        String loginId,
        String displayName,
        String email,
        String role
) {
    public static ProfileResponse from(AppUser user) {
        return new ProfileResponse(
                user.getLoginId(),
                user.getDisplayName(),
                user.getEmail(),
                user.getRole().name()
        );
    }
}
