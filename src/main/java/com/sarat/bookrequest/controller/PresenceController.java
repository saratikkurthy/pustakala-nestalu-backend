package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.service.AuthService;
import com.sarat.bookrequest.service.PresenceService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Presence heartbeat: any logged-in user pings this every ~30
 * seconds so the admin can see who is online.
 */
@RestController
@RequestMapping("/api/presence")
public class PresenceController {

    private final PresenceService presenceService;
    private final AuthService authService;

    public PresenceController(PresenceService presenceService,
                              AuthService authService) {
        this.presenceService = presenceService;
        this.authService = authService;
    }

    @PostMapping("/heartbeat")
    public ResponseEntity<Void> heartbeat(Authentication authentication) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        presenceService.heartbeat(user.getId());
        return ResponseEntity.ok().build();
    }
}
