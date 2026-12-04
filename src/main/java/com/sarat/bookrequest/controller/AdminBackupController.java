package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.service.BackupService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/**
 * Full data backup download (ADMIN only — see SecurityConfig).
 * Returns one JSON file with all users (no password hashes),
 * requests (including deleted), notes, events and notifications.
 */
@RestController
@RequestMapping("/api/admin/backup")
public class AdminBackupController {

    private final BackupService backupService;

    public AdminBackupController(BackupService backupService) {
        this.backupService = backupService;
    }

    @GetMapping
    public ResponseEntity<byte[]> downloadBackup() {
        String json = backupService.buildBackupJson();
        String filename = BackupService.backupFilename(LocalDateTime.now());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(filename, StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(json.getBytes(StandardCharsets.UTF_8));
    }
}
