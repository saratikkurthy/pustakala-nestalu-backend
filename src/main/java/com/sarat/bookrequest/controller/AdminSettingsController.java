package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.DailyTargetRequest;
import com.sarat.bookrequest.dto.DailyTargetResponse;
import com.sarat.bookrequest.dto.PhaseTargetsRequest;
import com.sarat.bookrequest.dto.PhaseTargetsResponse;
import com.sarat.bookrequest.service.BookRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin settings (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/settings")
public class AdminSettingsController {

    private final BookRequestService requestService;

    public AdminSettingsController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    /** The daily page-delivery target; pages is null when unset. */
    @GetMapping("/daily-target")
    public ResponseEntity<DailyTargetResponse> dailyTarget() {
        return ResponseEntity.ok(
                new DailyTargetResponse(requestService.getDailyTargetPages()));
    }

    /** Set the daily target (≥ 0); 0 clears it. */
    @PutMapping("/daily-target")
    public ResponseEntity<DailyTargetResponse> setDailyTarget(
            @Valid @RequestBody DailyTargetRequest request) {
        return ResponseEntity.ok(new DailyTargetResponse(
                requestService.setDailyTargetPages(request.pages())));
    }

    /** The per-phase daily targets (OCR / translation); null = unset. */
    @GetMapping("/phase-targets")
    public ResponseEntity<PhaseTargetsResponse> phaseTargets() {
        return ResponseEntity.ok(requestService.getPhaseTargets());
    }

    /** Set the per-phase daily targets. Each field applies on its
     *  own: null leaves it unchanged, 0 clears it, ≥ 1 sets it. */
    @PutMapping("/phase-targets")
    public ResponseEntity<PhaseTargetsResponse> setPhaseTargets(
            @Valid @RequestBody PhaseTargetsRequest request) {
        return ResponseEntity.ok(requestService.setPhaseTargets(
                request.ocrPages(), request.translationPages()));
    }
}
