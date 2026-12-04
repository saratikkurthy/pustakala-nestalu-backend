package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.AppUser;

/**
 * One staff member (ADMIN or HELPER) for the assignee dropdown.
 * loginId is included so the frontend can match the signed-in user
 * ("Assigned to me") without a user id in the auth state.
 */
public record StaffResponse(
        Long id,
        String loginId,
        String displayName,
        String role
) {
    public static StaffResponse from(AppUser user) {
        return new StaffResponse(
                user.getId(),
                user.getLoginId(),
                user.getDisplayName(),
                user.getRole() == null ? null : user.getRole().name());
    }
}
