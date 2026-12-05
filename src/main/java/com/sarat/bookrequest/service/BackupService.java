package com.sarat.bookrequest.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.sarat.bookrequest.dto.RestoreResultResponse;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.model.AdminNotification;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookFile;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestEvent;
import com.sarat.bookrequest.model.RequestNote;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AdminNotificationRepository;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.BookFileRepository;
import com.sarat.bookrequest.repository.BookRequestRepository;
import com.sarat.bookrequest.repository.RequestEventRepository;
import com.sarat.bookrequest.repository.RequestNoteRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Full data backup: every user, book request (including soft-deleted
 * ones, flagged), note, history event and admin notification as one
 * JSON document. Records are mapped by hand (never serialized from
 * entities) so password hashes can never leak into the export.
 *
 * Restore merges a backup back in: users are matched by loginId,
 * requests/notes/events/notifications are upserted by id. Existing
 * data is never deleted and existing passwords are never overwritten
 * (passwords are not part of a backup; brand-new users get a random
 * temporary password and must change it at first login).
 */
@Service
public class BackupService {

    private final AppUserRepository userRepository;
    private final BookRequestRepository requestRepository;
    private final RequestNoteRepository noteRepository;
    private final RequestEventRepository eventRepository;
    private final AdminNotificationRepository notificationRepository;
    private final BookFileRepository fileRepository;
    private final PasswordEncoder passwordEncoder;

    public BackupService(AppUserRepository userRepository,
                         BookRequestRepository requestRepository,
                         RequestNoteRepository noteRepository,
                         RequestEventRepository eventRepository,
                         AdminNotificationRepository notificationRepository,
                         BookFileRepository fileRepository,
                         PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.requestRepository = requestRepository;
        this.noteRepository = noteRepository;
        this.eventRepository = eventRepository;
        this.notificationRepository = notificationRepository;
        this.fileRepository = fileRepository;
        this.passwordEncoder = passwordEncoder;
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
        root.put("files", fileRepository.findAll().stream()
                .map(BackupService::fileMap)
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

    /**
     * Restore (merge) a backup produced by buildBackupJson.
     *
     * Users are matched by loginId: existing users get displayName,
     * email, role and enabled updated (password untouched); missing
     * users are created with a random temporary password and
     * mustChangePassword=true. Requests are upserted by id when the
     * row with that id is the same request (same requester + title);
     * otherwise they are inserted as new rows and their notes/events
     * are remapped to the new id. Notes, events and notifications are
     * upserted by id the same way. Nothing is ever deleted.
     */
    @Transactional
    public RestoreResultResponse restoreBackup(String json) {
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(json);
        } catch (JsonProcessingException e) {
            throw new BadRequestException("The uploaded file is not valid JSON.");
        }
        if (root == null || !root.isObject()
                || !root.hasNonNull("exportedAt")
                || !isArray(root, "users") || !isArray(root, "requests")
                || !isArray(root, "notes") || !isArray(root, "events")
                || !isArray(root, "notifications")) {
            throw new BadRequestException(
                    "This does not look like a Pustakala Nestalu backup file.");
        }

        // ---- Users (matched by loginId) ----
        Map<String, AppUser> usersByLoginId = new HashMap<>();
        Map<Long, AppUser> usersByBackupId = new HashMap<>();
        int usersCreated = 0;
        int usersUpdated = 0;
        for (JsonNode u : root.get("users")) {
            String loginId = text(u, "loginId");
            if (loginId == null || loginId.isBlank()) {
                continue;
            }
            loginId = loginId.trim();
            String displayName = text(u, "displayName");
            String email = blankToNull(text(u, "email"));
            Role role = parseRole(text(u, "role"));
            boolean enabled = u.path("enabled").asBoolean(true);
            AppUser user;
            var existing = userRepository.findByLoginId(loginId);
            if (existing.isPresent()) {
                user = existing.get();
                if (displayName != null && !displayName.isBlank()) {
                    user.setDisplayName(displayName.trim());
                }
                user.setEmail(email);
                user.setRole(role);
                user.setEnabled(enabled);
                // Password is deliberately never touched on restore.
                userRepository.save(user);
                usersUpdated++;
            } else {
                user = new AppUser(
                        loginId,
                        displayName == null || displayName.isBlank()
                                ? loginId : displayName.trim(),
                        email,
                        passwordEncoder.encode(UUID.randomUUID().toString()),
                        role);
                user.setEnabled(enabled);
                user.setMustChangePassword(true);
                userRepository.save(user);
                usersCreated++;
            }
            usersByLoginId.put(loginId, user);
            Long backupId = longOrNull(u, "id");
            if (backupId != null) {
                usersByBackupId.put(backupId, user);
            }
        }

        // ---- Requests (upsert by id, remap on conflict) ----
        Map<Long, BookRequest> requestsByBackupId = new HashMap<>();
        int requestsCreated = 0;
        int requestsUpdated = 0;
        for (JsonNode r : root.get("requests")) {
            AppUser owner = resolveOwner(r, usersByLoginId, usersByBackupId);
            String bookTitle = text(r, "bookTitle");
            if (owner == null || bookTitle == null || bookTitle.isBlank()) {
                continue;
            }
            Long backupId = longOrNull(r, "id");
            BookRequest target = null;
            boolean update = false;
            if (backupId != null) {
                var existing = requestRepository.findById(backupId);
                if (existing.isPresent()
                        && existing.get().getUser() != null
                        && owner.getLoginId().equals(existing.get().getUser().getLoginId())
                        && bookTitle.trim().equals(existing.get().getBookTitle())) {
                    target = existing.get();
                    update = true;
                }
            }
            if (target == null) {
                String email = blankToNull(text(r, "email"));
                if (email == null) {
                    email = owner.getEmail() == null ? "" : owner.getEmail();
                }
                target = new BookRequest(
                        owner,
                        textOr(r, "personName", owner.getDisplayName()),
                        email,
                        bookTitle.trim(),
                        intOrNull(r, "pagesRequested"),
                        blankToNull(text(r, "bookLink")),
                        blankToNull(text(r, "notes")));
            }
            applyRequestFields(target, r);
            BookRequest saved = requestRepository.save(target);
            if (saved == null) {
                saved = target;
            }
            if (backupId != null) {
                requestsByBackupId.put(backupId, saved);
            }
            if (update) {
                requestsUpdated++;
            } else {
                requestsCreated++;
            }
        }

        // Second pass: mergedIntoId references need the restored ids.
        for (JsonNode r : root.get("requests")) {
            Long backupId = longOrNull(r, "id");
            Long mergedIntoBackupId = longOrNull(r, "mergedIntoId");
            if (backupId == null || mergedIntoBackupId == null) {
                continue;
            }
            BookRequest target = requestsByBackupId.get(backupId);
            BookRequest primary = requestsByBackupId.get(mergedIntoBackupId);
            if (target != null && primary != null && primary.getId() != null) {
                target.setMergedIntoId(primary.getId());
                requestRepository.save(target);
            }
        }

        // Assignee references (backup user ids) remapped to live users.
        for (JsonNode r : root.get("requests")) {
            Long backupId = longOrNull(r, "id");
            Long assigneeBackupId = longOrNull(r, "assigneeId");
            if (backupId == null || assigneeBackupId == null) {
                continue;
            }
            BookRequest target = requestsByBackupId.get(backupId);
            if (target == null) {
                continue;
            }
            AppUser assignee = usersByBackupId.get(assigneeBackupId);
            if (assignee == null) {
                // Not in this file: keep the id only if that live user
                // exists and is staff; otherwise clear the assignment.
                var live = userRepository.findById(assigneeBackupId);
                if (live.isPresent()
                        && (live.get().getRole() == Role.ADMIN
                            || live.get().getRole() == Role.HELPER)) {
                    assignee = live.get();
                }
            }
            if (assignee != null && assignee.getId() != null) {
                target.setAssigneeId(assignee.getId());
                requestRepository.save(target);
            }
        }

        // ---- Notes (upsert by id, requestId remapped) ----
        int notes = 0;
        for (JsonNode n : root.get("notes")) {
            Long requestId = resolveRequestId(longOrNull(n, "requestId"), requestsByBackupId);
            if (requestId == null) {
                continue;
            }
            Long backupId = longOrNull(n, "id");
            RequestNote note = null;
            if (backupId != null) {
                var existing = noteRepository.findById(backupId);
                if (existing.isPresent() && requestId.equals(existing.get().getRequestId())) {
                    note = existing.get();
                }
            }
            if (note == null) {
                note = new RequestNote(requestId,
                        textOr(n, "author", "ADMIN"),
                        textOr(n, "authorName", "Admin"),
                        textOr(n, "text", ""));
            } else {
                note.setAuthor(textOr(n, "author", note.getAuthor()));
                note.setAuthorName(textOr(n, "authorName", note.getAuthorName()));
                note.setText(textOr(n, "text", note.getText()));
            }
            noteRepository.save(note);
            notes++;
        }

        // ---- Events (upsert by id, requestId remapped) ----
        int events = 0;
        for (JsonNode e : root.get("events")) {
            Long requestId = resolveRequestId(longOrNull(e, "requestId"), requestsByBackupId);
            if (requestId == null) {
                continue;
            }
            Long backupId = longOrNull(e, "id");
            RequestEvent event = null;
            if (backupId != null) {
                var existing = eventRepository.findById(backupId);
                if (existing.isPresent() && requestId.equals(existing.get().getRequestId())) {
                    event = existing.get();
                }
            }
            if (event == null) {
                event = new RequestEvent(requestId,
                        textOr(e, "bookTitle", ""),
                        textOr(e, "eventType", "EDITED"),
                        textOr(e, "description", ""));
            } else {
                event.setBookTitle(textOr(e, "bookTitle", event.getBookTitle()));
                event.setEventType(textOr(e, "eventType", event.getEventType()));
                event.setDescription(textOr(e, "description", event.getDescription()));
            }
            eventRepository.save(event);
            events++;
        }

        // ---- Notifications (upsert by id, requestId remapped) ----
        int notifications = 0;
        for (JsonNode n : root.get("notifications")) {
            Long requestId = resolveRequestId(longOrNull(n, "requestId"), requestsByBackupId);
            if (requestId == null) {
                continue;
            }
            Long backupId = longOrNull(n, "id");
            AdminNotification notification = null;
            if (backupId != null) {
                var existing = notificationRepository.findById(backupId);
                if (existing.isPresent() && requestId.equals(existing.get().getRequestId())) {
                    notification = existing.get();
                }
            }
            if (notification == null) {
                notification = new AdminNotification(
                        textOr(n, "type", "NEW_REQUEST"),
                        textOr(n, "message", ""),
                        requestId,
                        textOr(n, "bookTitle", ""),
                        textOr(n, "actorName", ""));
            } else {
                notification.setType(textOr(n, "type", notification.getType()));
                notification.setMessage(textOr(n, "message", notification.getMessage()));
                notification.setBookTitle(textOr(n, "bookTitle", notification.getBookTitle()));
                notification.setActorName(textOr(n, "actorName", notification.getActorName()));
            }
            notification.setReadFlag(n.path("read").asBoolean(false));
            notificationRepository.save(notification);
            notifications++;
        }

        // ---- Book files (upsert by id, requestId remapped) ----
        // Optional section: backups taken before book files existed
        // simply don't have it.
        int files = 0;
        if (isArray(root, "files")) {
            for (JsonNode f : root.get("files")) {
                Long requestId = resolveRequestId(longOrNull(f, "requestId"), requestsByBackupId);
                if (requestId == null) {
                    continue;
                }
                String url = blankToNull(text(f, "url"));
                if (url == null) {
                    continue;
                }
                Long backupId = longOrNull(f, "id");
                BookFile file = null;
                if (backupId != null) {
                    var existing = fileRepository.findById(backupId);
                    if (existing.isPresent() && requestId.equals(existing.get().getRequestId())) {
                        file = existing.get();
                    }
                }
                if (file == null) {
                    file = new BookFile(requestId, textOr(f, "label", "File"), url);
                } else {
                    file.setLabel(textOr(f, "label", file.getLabel()));
                    file.setUrl(url);
                }
                fileRepository.save(file);
                files++;
            }
        }

        return new RestoreResultResponse(usersCreated, usersUpdated,
                requestsCreated, requestsUpdated, notes, events, notifications, files);
    }

    private AppUser resolveOwner(JsonNode requestNode,
                                 Map<String, AppUser> usersByLoginId,
                                 Map<Long, AppUser> usersByBackupId) {
        String loginId = text(requestNode, "requesterLoginId");
        if (loginId != null && !loginId.isBlank()) {
            AppUser owner = usersByLoginId.get(loginId.trim());
            if (owner != null) {
                return owner;
            }
            // The user may exist in the live DB without being in this file.
            var live = userRepository.findByLoginId(loginId.trim());
            if (live.isPresent()) {
                return live.get();
            }
        }
        Long backupUserId = longOrNull(requestNode, "userId");
        return backupUserId == null ? null : usersByBackupId.get(backupUserId);
    }

    private Long resolveRequestId(Long backupRequestId,
                                  Map<Long, BookRequest> requestsByBackupId) {
        if (backupRequestId == null) {
            return null;
        }
        BookRequest mapped = requestsByBackupId.get(backupRequestId);
        if (mapped != null && mapped.getId() != null) {
            return mapped.getId();
        }
        // Not restored from this file: keep the id if such a request exists.
        return requestRepository.existsById(backupRequestId) ? backupRequestId : null;
    }

    private void applyRequestFields(BookRequest target, JsonNode r) {
        String personName = text(r, "personName");
        if (personName != null && !personName.isBlank()) {
            target.setPersonName(personName.trim());
        }
        String email = text(r, "email");
        if (email != null && !email.isBlank()) {
            target.setEmail(email.trim());
        }
        String bookTitle = text(r, "bookTitle");
        if (bookTitle != null && !bookTitle.isBlank()) {
            target.setBookTitle(bookTitle.trim());
        }
        LocalDateTime requestDate = dateTime(r, "requestDate");
        if (requestDate != null) {
            target.setRequestDate(requestDate);
        }
        target.setPagesRequested(intOrNull(r, "pagesRequested"));
        target.setPagesDelivered(r.path("pagesDelivered").asInt(0));
        target.setPagesOcr(r.path("pagesOcr").asInt(0));
        target.setPagesTranslated(r.path("pagesTranslated").asInt(0));
        target.setBookLink(blankToNull(text(r, "bookLink")));
        target.setNotes(blankToNull(text(r, "notes")));
        target.setStatus(parseStatus(text(r, "status")));
        target.setPriority(r.path("priority").asBoolean(false));
        target.setCompletedDate(dateTime(r, "completedDate"));
        target.setDueDate(dateTime(r, "dueDate"));
        target.setCoverImageUrl(blankToNull(text(r, "coverImageUrl")));
        target.setCategory(blankToNull(text(r, "category")));
        target.setLanguage(blankToNull(text(r, "language")));
        target.setGeneratedBookName(blankToNull(text(r, "generatedBookName")));
        target.setDeleted(r.path("deleted").asBoolean(false));
    }

    private static boolean isArray(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node != null && node.isArray();
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    private static String textOr(JsonNode node, String field, String fallback) {
        String value = text(node, field);
        return value == null ? fallback : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Long longOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isNumber() ? value.asLong() : null;
    }

    private static Integer intOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isNumber() ? value.asInt() : null;
    }

    private static LocalDateTime dateTime(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim(), DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Role parseRole(String value) {
        if (value == null || value.isBlank()) {
            return Role.USER;
        }
        try {
            return Role.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return Role.USER;
        }
    }

    private static RequestStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return RequestStatus.NEW;
        }
        try {
            return RequestStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return RequestStatus.NEW;
        }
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
        map.put("pagesOcr", request.getPagesOcr());
        map.put("pagesTranslated", request.getPagesTranslated());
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
        map.put("mergedIntoId", request.getMergedIntoId());
        map.put("assigneeId", request.getAssigneeId());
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

    private static Map<String, Object> fileMap(BookFile file) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", file.getId());
        map.put("requestId", file.getRequestId());
        map.put("label", file.getLabel());
        map.put("url", file.getUrl());
        map.put("createdAt", iso(file.getCreatedAt()));
        return map;
    }
}
