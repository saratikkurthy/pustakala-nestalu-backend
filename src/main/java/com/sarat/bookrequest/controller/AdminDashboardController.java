package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.DashboardResponse;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.service.AuthService;
import com.sarat.bookrequest.service.BookRequestService;
import com.sarat.bookrequest.service.EmailService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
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

    /**
     * Dashboard aggregates, optionally scoped to a request-date
     * range via ?from=yyyy-MM-dd&to=yyyy-MM-dd (either bound may be
     * omitted). Invalid dates are rejected with 400.
     */
    @GetMapping
    public ResponseEntity<DashboardResponse> dashboard(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        LocalDate fromDate = parseDate(from, "from");
        LocalDate toDate = parseDate(to, "to");
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new BadRequestException("'from' must not be after 'to'.");
        }
        return ResponseEntity.ok(requestService.dashboard(fromDate, toDate));
    }

    private static LocalDate parseDate(String value, String param) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new BadRequestException(
                    "Invalid date for '" + param + "': expected yyyy-MM-dd.");
        }
    }

    /** Send a test email to the logged-in admin and report the result. */
    @PostMapping("/test-email")
    public ResponseEntity<Map<String, String>> testEmail(Authentication authentication) {
        AppUser admin = authService.getUserByLoginId(authentication.getName());
        String result = emailService.sendTestEmail(admin.getEmail());
        return ResponseEntity.ok(Map.of("message", result));
    }
}
