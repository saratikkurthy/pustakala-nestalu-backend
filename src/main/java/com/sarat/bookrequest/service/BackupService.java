package com.sarat.bookrequest.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.sarat.bookrequest.model.AdminNotification;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestEvent;
import com.sarat.bookrequest.model.RequestNote;
import com.sarat.bookrequest.repository.AdminNotificationRepository;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.BookRequestRepository;
import com.sarat.bookrequest.repository.RequestEventRepository;
import com.sarat.bookrequest.repository.RequestNoteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Full data backup: every user, book request (including soft-deleted
 * ones, flagged), note, history event and admin notification as one
 * JSON document. Records are mapped by hand (never serialized from
 * entities) so password hashes can never leak into the export.
 */
@Service
public class BackupService {

    private final AppUserRepository userRepository;
    private final BookRequestRepository requestRepository;
    private final RequestNoteRepository noteRepository;
    private final RequestEventRepository eventRepository;
    private final AdminNotificationRepository notificationRepository;

    public BackupService(AppUserRepository userRepository,
                         BookRequestRepository requestRepository,
                         RequestNoteRepository noteRepository,
                         RequestEventRepository eventRepository,
                         AdminNotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.requestRepository = requestRepository;
        this.noteRepository = noteRepository;
        this.eventRepository = eventRepository;
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public String buildBackupJson() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("exportedAt", iso(LocalDateTime.now()));
        root.put("users", userRepository.findAllByOrderByCreatedAtAsc().stream()
                .map(BackupService::userMap)
                .toList());
        root.put("requests", requestRepository.findAll().stream()
                .map(BackupService::requestMap)
                .toList());
        root.put("notes", noteRepository.findAll().stream()
                .map(BackupService::noteMap)
                .toList());
        root.put("events", eventRepository.findAll().stream()
                .map(BackupService::eventMap)
                .toList());
        root.put("notifications", notificationRepository.findAll().stream()
                .map(BackupService::notificationMap)
                .toList());
        try {
            return new ObjectMapper()
                    .enable(SerializationFeature.INDENT_OUTPUT)
                    .writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not build backup JSON.", e);
        }
    }

    /** Download filename: pustakala-backup-YYYYMMDD-HHmm.json */
    public static String backupFilename(LocalDateTime now) {
        return "pustakala-backup-"
                + now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"))
                + ".json";
    }

    private static String iso(LocalDateTime value) {
        return value == null ? null
                : value.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    // NOTE: passwordHash is deliberately never included.
    private static Map<String, Object> userMap(AppUser user) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId());
        map.put("loginId", user.getLoginId());
        map.put("displayName", user.getDisplayName());
        map.put("email", user.getEmail());
        map.put("role", user.getRole() == null ? null : user.getRole().name());
        map.put("enabled", user.isEnabled());
        map.put("mustChangePassword", user.isMustChangePassword());
        map.put("createdAt", iso(user.getCreatedAt()));
        return map;
    }

    private static Map<String, Object> requestMap(BookRequest request) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", request.getId());
        map.put("userId", request.getUser() == null ? null : request.getUser().getId());
        map.put("requesterLoginId",
                request.getUser() == null ? null : request.getUser().getLoginId());
        map.put("personName", request.getPersonName());
        map.put("email", request.getEmail());
        map.put("bookTitle", request.getBookTitle());
        map.put("requestDate", iso(request.getRequestDate()));
        map.put("pagesRequested", request.getPagesRequested());
        map.put("pagesDelivered", request.getPagesDelivered());
        map.put("bookLink", request.getBookLink());
        map.put("notes", request.getNotes());
        map.put("status", request.getStatus() == null ? null : request.getStatus().name());
        map.put("priority", request.isPriority());
        map.put("completedDate", iso(request.getCompletedDate()));
        map.put("dueDate", iso(request.getDueDate()));
        map.put("coverImageUrl", request.getCoverImageUrl());
        map.put("category", request.getCategory());
        map.put("language", request.getLanguage());
        map.put("generatedBookName", request.getGeneratedBookName());
        map.put("deleted", request.isDeleted());
        map.put("createdAt", iso(request.getCreatedAt()));
        map.put("updatedAt", iso(request.getUpdatedAt()));
        return map;
    }

    private static Map<String, Object> noteMap(RequestNote note) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", note.getId());
        map.put("requestId", note.getRequestId());
        map.put("author", note.getAuthor());
        map.put("authorName", note.getAuthorName());
        map.put("text", note.getText());
        map.put("createdAt", iso(note.getCreatedAt()));
        return map;
    }

    private static Map<String, Object> eventMap(RequestEvent event) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", event.getId());
        map.put("requestId", event.getRequestId());
        map.put("bookTitle", event.getBookTitle());
        map.put("eventType", event.getEventType());
        map.put("description", event.getDescription());
        map.put("createdAt", iso(event.getCreatedAt()));
        return map;
    }

    private static Map<String, Object> notificationMap(AdminNotification notification) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", notification.getId());
        map.put("type", notification.getType());
        map.put("message", notification.getMessage());
        map.put("requestId", notification.getRequestId());
        map.put("bookTitle", notification.getBookTitle());
        map.put("actorName", notification.getActorName());
        map.put("read", notification.isReadFlag());
        map.put("createdAt", iso(notification.getCreatedAt()));
        return map;
    }
}
