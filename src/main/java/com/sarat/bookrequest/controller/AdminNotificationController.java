package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.AdminNotificationResponse;
import com.sarat.bookrequest.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Admin notification inbox (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/notifications")
public class AdminNotificationController {

    private final NotificationService notificationService;

    public AdminNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** Newest 50 notifications, newest first. */
    @GetMapping
    public ResponseEntity<List<AdminNotificationResponse>> list() {
        return ResponseEntity.ok(notificationService.list());
    }

    /** Unread count for the header bell badge. */
    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Long>> unreadCount() {
        return ResponseEntity.ok(Map.of("count", notificationService.unreadCount()));
    }

    /** Mark one notification read. */
    @PostMapping("/{id}/read")
    public ResponseEntity<AdminNotificationResponse> markRead(@PathVariable Long id) {
        return ResponseEntity.ok(notificationService.markRead(id));
    }

    /** Mark all notifications read. */
    @PostMapping("/read-all")
    public ResponseEntity<Map<String, Integer>> markAllRead() {
        return ResponseEntity.ok(Map.of("markedRead", notificationService.markAllRead()));
    }
}
