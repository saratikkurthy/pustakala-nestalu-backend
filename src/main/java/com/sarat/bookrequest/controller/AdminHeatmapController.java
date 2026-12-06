package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.HeatmapDayResponse;
import com.sarat.bookrequest.service.BookRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Pages-delivered-per-day heatmap (enforced by SecurityConfig: /api/admin/**). */
@RestController
public class AdminHeatmapController {

    private final BookRequestService requestService;

    public AdminHeatmapController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    /** Daily pages delivered for the last {@code days} days ending
     *  today (default 182, clamped to 30–366), zero-filled. The
     *  optional {@code metric} picks the phase: delivered (default),
     *  ocr or translation; anything else is rejected with 400. */
    @GetMapping("/api/admin/activity-heatmap")
    public ResponseEntity<List<HeatmapDayResponse>> activityHeatmap(
            @RequestParam(required = false) Integer days,
            @RequestParam(required = false) String metric) {
        return ResponseEntity.ok(requestService.activityHeatmap(days, metric));
    }
}
