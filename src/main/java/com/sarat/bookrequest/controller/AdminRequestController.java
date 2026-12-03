package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.AdminBookRequestResponse;
import com.sarat.bookrequest.dto.PagesDeliveredRequest;
import com.sarat.bookrequest.dto.StatusRequest;
import com.sarat.bookrequest.service.BookRequestService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Admin-only request queue (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/requests")
public class AdminRequestController {

    private final BookRequestService requestService;

    public AdminRequestController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    /** All requests, oldest first (work queue order). */
    @GetMapping
    public ResponseEntity<List<AdminBookRequestResponse>> allRequests() {
        return ResponseEntity.ok(requestService.allRequests());
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<AdminBookRequestResponse> updateStatus(
            @PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return ResponseEntity.ok(requestService.updateStatus(id, request.status()));
    }

    @PatchMapping("/{id}/pages-delivered")
    public ResponseEntity<AdminBookRequestResponse> updatePagesDelivered(
            @PathVariable Long id, @Valid @RequestBody PagesDeliveredRequest request) {
        return ResponseEntity.ok(requestService.updatePagesDelivered(id, request.pagesDelivered()));
    }
}
