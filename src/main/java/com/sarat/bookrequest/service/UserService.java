package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.CreateUserRequest;
import com.sarat.bookrequest.dto.UserResponse;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.ConflictException;
import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(AppUserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        if (userRepository.existsByLoginId(request.loginId())) {
            throw new ConflictException(
                    "A user with login ID '" + request.loginId() + "' already exists.");
        }
        AppUser user = new AppUser(
                request.loginId(),
                request.displayName(),
                request.email(),
                passwordEncoder.encode(request.defaultPassword()),
                Role.USER);
        user.setEnabled(true);
        user.setMustChangePassword(true);
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAllByOrderByCreatedAtAsc().stream()
                .map(UserResponse::from)
                .toList();
    }

    @Transactional
    public UserResponse setEnabled(Long id, boolean enabled) {
        AppUser user = getUser(id);
        if (!enabled && user.getRole() == Role.ADMIN) {
            throw new BadRequestException("Admin accounts cannot be disabled.");
        }
        user.setEnabled(enabled);
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserResponse resetPassword(Long id, String newPassword) {
        AppUser user = getUser(id);
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(true);
        return UserResponse.from(userRepository.save(user));
    }

    private AppUser getUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("User not found."));
    }
}
