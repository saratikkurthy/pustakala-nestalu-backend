package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.DailyTargetRequest;
import com.sarat.bookrequest.dto.DailyTargetResponse;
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
}
