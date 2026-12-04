package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.ChangePasswordRequest;
import com.sarat.bookrequest.dto.ForgotPasswordRequest;
import com.sarat.bookrequest.dto.LoginRequest;
import com.sarat.bookrequest.dto.LoginResponse;
import com.sarat.bookrequest.dto.PasswordResetConfirmRequest;
import com.sarat.bookrequest.service.AuthService;
import com.sarat.bookrequest.service.PasswordResetService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService authService, PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(Authentication authentication,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(authentication.getName(), request);
        return ResponseEntity.noContent().build();
    }

    /**
     * Self-service "forgot password". Always returns the same generic
     * message (no user enumeration); a reset link is emailed only when
     * the identifier matches an enabled account.
     */
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {
        passwordResetService.forgotPassword(request);
        return ResponseEntity.ok(Map.of("message",
                "If an account matches, a password reset link has been sent to its email address."));
    }

    /** Complete a password reset using the token from the emailed link. */
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message",
                "Your password has been reset. You can now log in."));
    }
}
