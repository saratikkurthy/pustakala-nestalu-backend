package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.ProfileResponse;
import com.sarat.bookrequest.dto.UpdateProfileRequest;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.service.AuthService;
import com.sarat.bookrequest.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The logged-in user's own profile (any role). */
@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final UserService userService;
    private final AuthService authService;

    public ProfileController(UserService userService, AuthService authService) {
        this.userService = userService;
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<ProfileResponse> getProfile(Authentication authentication) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.ok(userService.getProfile(user));
    }

    @PutMapping
    public ResponseEntity<ProfileResponse> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequest request) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.ok(userService.updateProfile(user, request));
    }
}
