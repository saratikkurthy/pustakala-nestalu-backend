package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.ForgotPasswordRequest;
import com.sarat.bookrequest.dto.PasswordResetConfirmRequest;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.PasswordResetToken;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.PasswordResetTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PasswordResetServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PasswordResetTokenRepository tokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailService emailService;

    private PasswordResetService service;
    private AppUser user;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(userRepository, tokenRepository,
                passwordEncoder, emailService, "https://example.com/");
        user = new AppUser("ram", "Ram Kumar", "ram@example.com", "encoded:secret1", Role.USER);
        ReflectionTestUtils.setField(user, "id", 7L);
        user.setEnabled(true);
        user.setMustChangePassword(true);
        when(passwordEncoder.encode(anyString()))
                .thenAnswer(inv -> "encoded:" + inv.getArgument(0));
        when(userRepository.save(any(AppUser.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(tokenRepository.save(any(PasswordResetToken.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void forgotPassword_knownLoginId_savesHashedTokenAndEmailsLink() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));

        service.forgotPassword(new ForgotPasswordRequest("ram"));

        ArgumentCaptor<PasswordResetToken> captor =
                ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(captor.capture());
        PasswordResetToken saved = captor.getValue();
        assertEquals(7L, saved.getUserId());
        assertFalse(saved.isUsedFlag());
        assertTrue(saved.getExpiresAt().isAfter(LocalDateTime.now().plusMinutes(25)));
        assertTrue(saved.getExpiresAt().isBefore(LocalDateTime.now().plusMinutes(35)));
        // Only the SHA-256 hash is stored (64 hex chars), never the raw token.
        assertEquals(64, saved.getTokenHash().length());
        verify(emailService).sendEmail(eq("ram@example.com"), anyString(),
                contains("https://example.com/reset-password?token="));
    }

    @Test
    void forgotPassword_byEmail_findsUser() {
        when(userRepository.findByLoginId("ram@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("ram@example.com"))
                .thenReturn(List.of(user));

        service.forgotPassword(new ForgotPasswordRequest("ram@example.com"));

        verify(tokenRepository).save(any(PasswordResetToken.class));
        verify(emailService).sendEmail(eq("ram@example.com"), anyString(), anyString());
    }

    @Test
    void forgotPassword_unknownIdentifier_doesNothing() {
        when(userRepository.findByLoginId("ghost")).thenReturn(Optional.empty());
        when(userRepository.findByEmailIgnoreCase("ghost")).thenReturn(List.of());

        service.forgotPassword(new ForgotPasswordRequest("ghost"));

        verify(tokenRepository, never()).save(any());
        verify(emailService, never()).sendEmail(anyString(), anyString(), anyString());
    }

    @Test
    void forgotPassword_disabledUser_doesNothing() {
        user.setEnabled(false);
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));

        service.forgotPassword(new ForgotPasswordRequest("ram"));

        verify(tokenRepository, never()).save(any());
        verify(emailService, never()).sendEmail(anyString(), anyString(), anyString());
    }

    @Test
    void resetPassword_success_changesPasswordClearsFlagAndBurnsToken() {
        PasswordResetToken token = new PasswordResetToken(
                7L, PasswordResetService.hashToken("raw-token-123"),
                LocalDateTime.now().plusMinutes(20));
        when(tokenRepository.findByTokenHash(PasswordResetService.hashToken("raw-token-123")))
                .thenReturn(Optional.of(token));
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        service.resetPassword(new PasswordResetConfirmRequest("raw-token-123", "newsecret2"));

        assertEquals("encoded:newsecret2", user.getPasswordHash());
        assertFalse(user.isMustChangePassword());
        assertTrue(token.isUsedFlag());
    }

    @Test
    void resetPassword_expiredToken_throwsBadRequest() {
        PasswordResetToken token = new PasswordResetToken(
                7L, PasswordResetService.hashToken("raw-token-123"),
                LocalDateTime.now().minusMinutes(1));
        when(tokenRepository.findByTokenHash(PasswordResetService.hashToken("raw-token-123")))
                .thenReturn(Optional.of(token));

        assertThrows(BadRequestException.class, () -> service.resetPassword(
                new PasswordResetConfirmRequest("raw-token-123", "newsecret2")));
    }

    @Test
    void resetPassword_usedToken_throwsBadRequest() {
        PasswordResetToken token = new PasswordResetToken(
                7L, PasswordResetService.hashToken("raw-token-123"),
                LocalDateTime.now().plusMinutes(20));
        token.setUsedFlag(true);
        when(tokenRepository.findByTokenHash(PasswordResetService.hashToken("raw-token-123")))
                .thenReturn(Optional.of(token));

        assertThrows(BadRequestException.class, () -> service.resetPassword(
                new PasswordResetConfirmRequest("raw-token-123", "newsecret2")));
    }

    @Test
    void resetPassword_unknownToken_throwsBadRequest() {
        when(tokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class, () -> service.resetPassword(
                new PasswordResetConfirmRequest("no-such-token", "newsecret2")));
    }

    @Test
    void resetPassword_shortPassword_throwsBadRequest() {
        assertThrows(BadRequestException.class, () -> service.resetPassword(
                new PasswordResetConfirmRequest("raw-token-123", "short")));
    }

    @Test
    void hashToken_isStableSha256Hex() {
        String hash = PasswordResetService.hashToken("raw-token-123");
        assertEquals(hash, PasswordResetService.hashToken("raw-token-123"));
        assertEquals(64, hash.length());
        assertNotEquals(hash, PasswordResetService.hashToken("other-token"));
    }
}
