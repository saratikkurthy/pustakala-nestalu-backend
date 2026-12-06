package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.PhaseStatResponse;
import com.sarat.bookrequest.service.BookRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Phase bottleneck stats (enforced by SecurityConfig: /api/admin/**). */
@RestController
public class AdminPhaseStatsController {

    private final BookRequestService requestService;

    public AdminPhaseStatsController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    /** Per pipeline phase: current book count, average days spent in
     *  the phase (from status-change history) and pages remaining. */
    @GetMapping("/api/admin/phase-stats")
    public ResponseEntity<List<PhaseStatResponse>> phaseStats() {
        return ResponseEntity.ok(requestService.phaseStats());
    }
}
