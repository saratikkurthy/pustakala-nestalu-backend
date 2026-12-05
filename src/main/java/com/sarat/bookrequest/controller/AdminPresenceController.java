package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.OnlineUserResponse;
import com.sarat.bookrequest.service.PresenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Who is online right now (ADMIN-only — see SecurityConfig; helpers
 * do not see presence).
 */
@RestController
@RequestMapping("/api/admin/presence")
public class AdminPresenceController {

    private final PresenceService presenceService;

    public AdminPresenceController(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    @GetMapping
    public ResponseEntity<List<OnlineUserResponse>> onlineUsers() {
        return ResponseEntity.ok(presenceService.listOnlineUsers());
    }
}
