package com.sarat.bookrequest.dto;

public record LoginResponse(
        String token,
        String loginId,
        String role,
        String displayName,
        String email,
        boolean mustChangePassword
) {
}
