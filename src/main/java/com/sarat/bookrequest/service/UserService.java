package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.CreateUserRequest;
import com.sarat.bookrequest.dto.ImportResultResponse;
import com.sarat.bookrequest.dto.ProfileResponse;
import com.sarat.bookrequest.dto.UpdateProfileRequest;
import com.sarat.bookrequest.dto.UpdateUserRequest;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
                request.role() == null ? Role.USER : request.role());
        user.setEnabled(true);
        user.setMustChangePassword(true);
        return UserResponse.from(userRepository.save(user));
    }

    /**
     * Bulk-create users from CSV text. Header row required with columns:
     * loginId, displayName, email, defaultPassword (role optional:
     * USER, HELPER or ADMIN, default USER). Valid rows are created even if
     * others fail; failures are reported per row (header is line 1).
     * New users must change their password at first login.
     */
    @Transactional
    public ImportResultResponse importUsers(String csv) {
        List<List<String>> rows = CsvParser.parse(csv);
        if (rows.isEmpty()) {
            throw new BadRequestException("CSV file is empty.");
        }
        Map<String, Integer> columns = new HashMap<>();
        List<String> header = rows.get(0);
        for (int i = 0; i < header.size(); i++) {
            columns.putIfAbsent(
                    header.get(i).trim().toLowerCase().replaceAll("[\\s_]+", ""), i);
        }
        for (String required : List.of("loginid", "displayname", "email", "defaultpassword")) {
            if (!columns.containsKey(required)) {
                throw new BadRequestException(
                        "CSV header must include loginId, displayName, email and defaultPassword columns.");
            }
        }
        int imported = 0;
        List<ImportResultResponse.ImportRowError> errors = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            int line = r + 1;
            try {
                importUserRow(rows.get(r), columns);
                imported++;
            } catch (BadRequestException | ConflictException e) {
                errors.add(new ImportResultResponse.ImportRowError(line, e.getMessage()));
            }
        }
        return new ImportResultResponse(imported, errors.size(), errors);
    }

    private void importUserRow(List<String> row, Map<String, Integer> columns) {
        String loginId = cell(row, columns, "loginid");
        String displayName = cell(row, columns, "displayname");
        String email = cell(row, columns, "email");
        String defaultPassword = cell(row, columns, "defaultpassword");
        String roleText = cell(row, columns, "role");
        if (loginId == null || loginId.isBlank()) {
            throw new BadRequestException("loginId is required.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new BadRequestException("displayName is required.");
        }
        if (email == null || !email.contains("@")) {
            throw new BadRequestException("email '" + email + "' is not valid.");
        }
        if (defaultPassword == null || defaultPassword.isBlank()) {
            throw new BadRequestException("defaultPassword is required.");
        }
        Role role = Role.USER;
        if (roleText != null && !roleText.isBlank()) {
            try {
                role = Role.valueOf(roleText.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException(
                        "role '" + roleText.trim() + "' is not valid (use USER, HELPER or ADMIN).");
            }
        }
        if (userRepository.existsByLoginId(loginId.trim())) {
            throw new ConflictException(
                    "A user with login ID '" + loginId.trim() + "' already exists.");
        }
        AppUser user = new AppUser(
                loginId.trim(),
                displayName.trim(),
                email.trim(),
                passwordEncoder.encode(defaultPassword),
                role);
        user.setEnabled(true);
        user.setMustChangePassword(true);
        userRepository.save(user);
    }

    private String cell(List<String> row, Map<String, Integer> columns, String key) {
        Integer idx = columns.get(key);
        if (idx == null || idx >= row.size()) {
            return null;
        }
        return row.get(idx);
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAllByOrderByCreatedAtAsc().stream()
                .map(UserResponse::from)
                .toList();
    }

    /**
     * Admin edit of a user's display name, email and (optionally) role.
     * loginId never changes. A blank email clears the stored email.
     * The last remaining ADMIN cannot be demoted (lockout guard, same
     * spirit as "admin accounts cannot be disabled").
     */
    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        AppUser user = getUser(id);
        String email = request.email() == null || request.email().isBlank()
                ? null : request.email().trim();
        if (email != null && !email.contains("@")) {
            throw new BadRequestException("email '" + email + "' is not valid.");
        }
        if (request.role() != null && request.role() != user.getRole()) {
            if (user.getRole() == Role.ADMIN
                    && userRepository.countByRole(Role.ADMIN) <= 1) {
                throw new BadRequestException(
                        "Cannot change the role of the last admin account.");
            }
            user.setRole(request.role());
        }
        user.setDisplayName(request.displayName().trim());
        user.setEmail(email);
        return UserResponse.from(userRepository.save(user));
    }

    /** The caller's own profile (any role). */
    @Transactional(readOnly = true)
    public ProfileResponse getProfile(AppUser user) {
        return ProfileResponse.from(user);
    }

    /**
     * The caller edits their own display name and email. Same
     * validation style as the admin user edit: a blank email clears
     * it, a present value must look like an email address.
     */
    @Transactional
    public ProfileResponse updateProfile(AppUser user, UpdateProfileRequest request) {
        if (request.displayName() == null || request.displayName().isBlank()) {
            throw new BadRequestException("displayName is required.");
        }
        String email = request.email() == null || request.email().isBlank()
                ? null : request.email().trim();
        if (email != null && !email.contains("@")) {
            throw new BadRequestException("email '" + email + "' is not valid.");
        }
        user.setDisplayName(request.displayName().trim());
        user.setEmail(email);
        return ProfileResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserResponse setEnabled(Long id, boolean enabled) {        AppUser user = getUser(id);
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
