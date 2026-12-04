package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.ActivityEventResponse;
import com.sarat.bookrequest.service.BookRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Global activity feed (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/activity")
public class AdminActivityController {

    private final BookRequestService requestService;

    public AdminActivityController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    /** Newest activity across all book requests, newest first. */
    @GetMapping
    public ResponseEntity<List<ActivityEventResponse>> activity(
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(requestService.activityFeed(limit));
    }
}
