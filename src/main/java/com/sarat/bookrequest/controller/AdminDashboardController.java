package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.DashboardResponse;
import com.sarat.bookrequest.service.BookRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin dashboard (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    private final BookRequestService requestService;

    public AdminDashboardController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public ResponseEntity<DashboardResponse> dashboard() {
        return ResponseEntity.ok(requestService.dashboard());
    }
}
