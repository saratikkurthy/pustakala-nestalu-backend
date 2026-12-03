package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.ChangePasswordRequest;
import com.sarat.bookrequest.dto.LoginRequest;
import com.sarat.bookrequest.dto.LoginResponse;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.ForbiddenException;
import com.sarat.bookrequest.exception.UnauthorizedException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthService authService;

    private AppUser user;

    @BeforeEach
    void setUp() {
        user = new AppUser("ram", "Ram Kumar", "ram@example.com", "encoded:secret1", Role.USER);
        user.setEnabled(true);
        user.setMustChangePassword(true);
        when(passwordEncoder.encode(anyString()))
                .thenAnswer(inv -> "encoded:" + inv.getArgument(0));
        when(passwordEncoder.matches(anyString(), anyString()))
                .thenAnswer(inv -> ("encoded:" + inv.getArgument(0)).equals(inv.getArgument(1)));
        when(userRepository.save(any(AppUser.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void login_success_returnsTokenAndProfile() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user)).thenReturn("jwt-token");

        LoginResponse response = authService.login(new LoginRequest("ram", "secret1"));

        assertEquals("jwt-token", response.token());
        assertEquals("ram", response.loginId());
        assertEquals("USER", response.role());
        assertEquals("Ram Kumar", response.displayName());
        assertEquals("ram@example.com", response.email());
        assertTrue(response.mustChangePassword());
    }

    @Test
    void login_unknownUser_throwsUnauthorized() {
        when(userRepository.findByLoginId("ghost")).thenReturn(Optional.empty());

        assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("ghost", "secret1")));
    }

    @Test
    void login_wrongPassword_throwsUnauthorized() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));

        assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("ram", "wrong-pass")));
    }

    @Test
    void login_disabledUser_throwsForbidden() {
        user.setEnabled(false);
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));

        assertThrows(ForbiddenException.class,
                () -> authService.login(new LoginRequest("ram", "secret1")));
    }

    @Test
    void changePassword_success_clearsMustChangeFlag() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));

        authService.changePassword("ram", new ChangePasswordRequest("secret1", "newsecret2"));

        assertFalse(user.isMustChangePassword());
        assertEquals("encoded:newsecret2", user.getPasswordHash());
    }

    @Test
    void changePassword_wrongCurrent_throwsUnauthorized() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));

        assertThrows(UnauthorizedException.class, () -> authService.changePassword(
                "ram", new ChangePasswordRequest("not-the-password", "newsecret2")));
    }

    @Test
    void changePassword_sameAsCurrent_throwsBadRequest() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> authService.changePassword(
                "ram", new ChangePasswordRequest("secret1", "secret1")));
    }
}
