package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.DashboardResponse;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.service.AuthService;
import com.sarat.bookrequest.service.BookRequestService;
import com.sarat.bookrequest.service.EmailService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Admin dashboard (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    private final BookRequestService requestService;
    private final EmailService emailService;
    private final AuthService authService;

    public AdminDashboardController(BookRequestService requestService,
                                    EmailService emailService,
                                    AuthService authService) {
        this.requestService = requestService;
        this.emailService = emailService;
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<DashboardResponse> dashboard() {
        return ResponseEntity.ok(requestService.dashboard());
    }

    /** Send a test email to the logged-in admin and report the result. */
    @PostMapping("/test-email")
    public ResponseEntity<Map<String, String>> testEmail(Authentication authentication) {
        AppUser admin = authService.getUserByLoginId(authentication.getName());
        String result = emailService.sendTestEmail(admin.getEmail());
        return ResponseEntity.ok(Map.of("message", result));
    }
}
