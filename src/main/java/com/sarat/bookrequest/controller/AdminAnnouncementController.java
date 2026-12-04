package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.AnnouncementRequest;
import com.sarat.bookrequest.service.AnnouncementService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Admin announcement email to all users (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/announcements")
public class AdminAnnouncementController {

    private final AnnouncementService announcementService;

    public AdminAnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    /** Sends the announcement; returns how many addresses it went to. */
    @PostMapping
    public ResponseEntity<Map<String, Integer>> send(
            @Valid @RequestBody AnnouncementRequest request) {
        int sent = announcementService.sendAnnouncement(request.subject(), request.body());
        return ResponseEntity.ok(Map.of("sent", sent));
    }
}
