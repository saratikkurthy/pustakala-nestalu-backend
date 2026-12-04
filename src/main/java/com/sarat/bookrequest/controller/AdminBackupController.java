package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.RestoreResultResponse;
import com.sarat.bookrequest.service.BackupService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

/**
 * Full data backup download + restore (ADMIN only — see
 * SecurityConfig). Download returns one JSON file with all users
 * (no password hashes), requests (including deleted), notes, events
 * and notifications. Restore merges such a file back in.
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

    /** Restore (merge) an uploaded backup JSON file. */
    @PostMapping(value = "/restore", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<RestoreResultResponse> restoreBackup(
            @RequestParam("file") MultipartFile file) throws IOException {
        String json = new String(file.getBytes(), StandardCharsets.UTF_8);
        return ResponseEntity.ok(backupService.restoreBackup(json));
    }
}
