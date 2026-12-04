package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.PlanTodayResponse;
import com.sarat.bookrequest.service.BookRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** "Plan my day" (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin")
public class AdminPlanController {

    private final BookRequestService requestService;

    public AdminPlanController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    /**
     * Open books to work on today, picked in worklist priority order
     * until their remaining pages reach the target (the pages param,
     * else the daily target, else the recent delivery pace, else 500).
     */
    @GetMapping("/plan-today")
    public ResponseEntity<PlanTodayResponse> planToday(
            @RequestParam(name = "pages", required = false) Integer pages) {
        return ResponseEntity.ok(requestService.planToday(pages));
    }
}
