package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.StaffResponse;
import com.sarat.bookrequest.service.BookRequestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Staff list (ADMIN + HELPER) for the assignee dropdown. Lives outside
 * /api/admin/users/** (which is ADMIN-only) so helpers can load it too;
 * the general /api/admin/** rule (ADMIN+HELPER) covers this path.
 */
@RestController
@RequestMapping("/api/admin/staff")
public class AdminStaffController {

    private final BookRequestService requestService;

    public AdminStaffController(BookRequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping
    public ResponseEntity<List<StaffResponse>> listStaff() {
        return ResponseEntity.ok(requestService.listStaff());
    }
}
