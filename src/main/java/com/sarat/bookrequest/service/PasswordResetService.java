package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.ForgotPasswordRequest;
import com.sarat.bookrequest.dto.PasswordResetConfirmRequest;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.PasswordResetToken;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.PasswordResetTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Self-service password reset ("forgot password"). A random token is
 * emailed to the user; only its SHA-256 hash is stored, valid for 30
 * minutes and single-use. The forgot-password endpoint always answers
 * generically so accounts cannot be enumerated.
 */
@Service
public class PasswordResetService {

    static final long TOKEN_VALID_MINUTES = 30;

    private final AppUserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final String frontendUrl;

    public PasswordResetService(AppUserRepository userRepository,
                                PasswordResetTokenRepository tokenRepository,
                                PasswordEncoder passwordEncoder,
                                EmailService emailService,
                                @Value("${app.frontend-url:}") String frontendUrl) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.frontendUrl = frontendUrl == null ? "" : frontendUrl.trim().replaceAll("/+$", "");
    }

    /**
     * If the identifier (login ID or email) matches an enabled user
     * with an email address, create a reset token and email the link.
     * Otherwise do nothing — the caller always returns the same
     * generic response either way.
     */
    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String identifier = request.identifier() == null ? "" : request.identifier().trim();
        if (identifier.isBlank()) {
            return;
        }
        Optional<AppUser> found = userRepository.findByLoginId(identifier);
        if (found.isEmpty()) {
            found = userRepository.findByEmailIgnoreCase(identifier).stream().findFirst();
        }
        AppUser user = found.orElse(null);
        if (user == null || !user.isEnabled()
                || user.getEmail() == null || user.getEmail().isBlank()) {
            return;
        }
        String rawToken = UUID.randomUUID().toString();
        tokenRepository.save(new PasswordResetToken(
                user.getId(),
                hashToken(rawToken),
                LocalDateTime.now().plusMinutes(TOKEN_VALID_MINUTES)));
        String link = frontendUrl + "/reset-password?token=" + rawToken;
        String body = "Namaste " + user.getDisplayName() + ",\n\n"
                + "We received a request to reset the password for your "
                + "Pustakala Nestalu account (" + user.getLoginId() + ").\n\n"
                + "Open this link to set a new password:\n"
                + link + "\n\n"
                + "The link is valid for " + TOKEN_VALID_MINUTES
                + " minutes and can be used only once. "
                + "If you did not request this, you can ignore this email — "
                + "your password will not change.\n\n"
                + "— Pustakala Nestalu\n";
        emailService.sendEmail(user.getEmail(),
                "Pustakala Nestalu — reset your password", body);
    }

    /**
     * Complete a reset: verify the token (exists, unused, unexpired),
     * set the new password and burn the token. The user no longer has
     * to change the password at next login.
     */
    @Transactional
    public void resetPassword(PasswordResetConfirmRequest request) {
        if (request.newPassword() == null || request.newPassword().length() < 6) {
            throw new BadRequestException("newPassword must be at least 6 characters");
        }
        PasswordResetToken token = tokenRepository
                .findByTokenHash(hashToken(request.token() == null ? "" : request.token().trim()))
                .orElseThrow(() -> new BadRequestException(invalidLinkMessage()));
        if (token.isUsedFlag() || token.getExpiresAt() == null
                || token.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException(invalidLinkMessage());
        }
        AppUser user = userRepository.findById(token.getUserId())
                .orElseThrow(() -> new BadRequestException(invalidLinkMessage()));
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);
        token.setUsedFlag(true);
        tokenRepository.save(token);
    }

    private static String invalidLinkMessage() {
        return "This password reset link is invalid or has expired. "
                + "Please request a new one.";
    }

    /** SHA-256 hex digest of the raw token (what we store and look up). */
    static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(
                    digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is guaranteed on every JVM.
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
