package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.ChangePasswordRequest;
import com.sarat.bookrequest.dto.LoginRequest;
import com.sarat.bookrequest.dto.LoginResponse;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.ForbiddenException;
import com.sarat.bookrequest.exception.UnauthorizedException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(AppUserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        AppUser user = userRepository.findByLoginId(request.loginId())
                .orElseThrow(() -> new UnauthorizedException("Invalid login ID or password."));
        if (!user.isEnabled()) {
            throw new ForbiddenException("Your account has been disabled. Please contact the admin.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid login ID or password.");
        }
        String token = jwtService.generateToken(user);
        return new LoginResponse(token, user.getLoginId(), user.getRole().name(),
                user.getDisplayName(), user.getEmail(), user.isMustChangePassword());
    }

    @Transactional
    public void changePassword(String loginId, ChangePasswordRequest request) {
        AppUser user = getUserByLoginId(loginId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new UnauthorizedException("Current password is incorrect.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BadRequestException("New password must be different from the current password.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);
    }

    public AppUser getUserByLoginId(String loginId) {
        return userRepository.findByLoginId(loginId)
                .orElseThrow(() -> new UnauthorizedException("Authentication required. Please log in."));
    }
}
