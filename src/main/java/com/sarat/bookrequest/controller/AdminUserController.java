package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.CreateUserRequest;
import com.sarat.bookrequest.dto.EnabledRequest;
import com.sarat.bookrequest.dto.ImportResultResponse;
import com.sarat.bookrequest.dto.ResetPasswordRequest;
import com.sarat.bookrequest.dto.UpdateUserRequest;
import com.sarat.bookrequest.dto.UserResponse;
import com.sarat.bookrequest.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Admin-only user management (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public ResponseEntity<UserResponse> createUser(@Valid @RequestBody CreateUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createUser(request));
    }

    /** Bulk-create users from CSV text (admin initial setup). */
    @PostMapping(value = "/import", consumes = {"text/csv", "text/plain"})
    public ResponseEntity<ImportResultResponse> importUsers(@RequestBody String csv) {
        return ResponseEntity.ok(userService.importUsers(csv));
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> listUsers() {
        return ResponseEntity.ok(userService.listUsers());
    }

    /** Edit a user's display name, email and role (loginId is fixed). */
    @PutMapping("/{id}")
    public ResponseEntity<UserResponse> updateUser(@PathVariable Long id,
                                                   @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(userService.updateUser(id, request));
    }

    @PatchMapping("/{id}/enabled")
    public ResponseEntity<UserResponse> setEnabled(@PathVariable Long id,
                                                   @Valid @RequestBody EnabledRequest request) {
        return ResponseEntity.ok(userService.setEnabled(id, request.enabled()));
    }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<UserResponse> resetPassword(@PathVariable Long id,
                                                      @Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(userService.resetPassword(id, request.newPassword()));
    }
}
