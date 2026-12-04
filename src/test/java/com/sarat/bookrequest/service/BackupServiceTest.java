package com.sarat.bookrequest.service;

import com.sarat.bookrequest.model.AdminNotification;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestEvent;
import com.sarat.bookrequest.model.RequestNote;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AdminNotificationRepository;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.BookRequestRepository;
import com.sarat.bookrequest.repository.RequestEventRepository;
import com.sarat.bookrequest.repository.RequestNoteRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BackupServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private BookRequestRepository requestRepository;

    @Mock
    private RequestNoteRepository noteRepository;

    @Mock
    private RequestEventRepository eventRepository;

    @Mock
    private AdminNotificationRepository notificationRepository;

    @InjectMocks
    private BackupService backupService;

    @Test
    void buildBackupJson_includesAllSectionsAndExcludesPasswordHash() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com",
                "secret-hash-value", Role.USER);
        ReflectionTestUtils.setField(user, "id", 7L);
        BookRequest request = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Gitagovinda", 300, null, null);
        ReflectionTestUtils.setField(request, "id", 3L);
        RequestNote note = new RequestNote(3L, "ADMIN", "Admin", "OCR started");
        ReflectionTestUtils.setField(note, "id", 5L);
        RequestEvent event = new RequestEvent(3L, "Gitagovinda", "CREATED", "Request created");
        ReflectionTestUtils.setField(event, "id", 9L);
        AdminNotification notification = new AdminNotification(
                "NEW_REQUEST", "Ram Kumar requested \"Gitagovinda\"", 3L, "Gitagovinda", "Ram Kumar");
        ReflectionTestUtils.setField(notification, "id", 11L);

        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findAll()).thenReturn(List.of(request));
        when(noteRepository.findAll()).thenReturn(List.of(note));
        when(eventRepository.findAll()).thenReturn(List.of(event));
        when(notificationRepository.findAll()).thenReturn(List.of(notification));

        String json = backupService.buildBackupJson();

        assertTrue(json.contains("\"exportedAt\""));
        assertTrue(json.contains("\"users\""));
        assertTrue(json.contains("\"requests\""));
        assertTrue(json.contains("\"notes\""));
        assertTrue(json.contains("\"events\""));
        assertTrue(json.contains("\"notifications\""));
        assertTrue(json.contains("\"loginId\" : \"ram\""));
        assertTrue(json.contains("\"bookTitle\" : \"Gitagovinda\""));
        assertTrue(json.contains("\"text\" : \"OCR started\""));
        assertTrue(json.contains("\"eventType\" : \"CREATED\""));
        assertTrue(json.contains("\"type\" : \"NEW_REQUEST\""));
        // The password hash must never appear in a backup.
        assertFalse(json.contains("passwordHash"));
        assertFalse(json.contains("secret-hash-value"));
    }

    @Test
    void buildBackupJson_includesDeletedRequestsWithFlag() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "h", Role.USER);
        ReflectionTestUtils.setField(user, "id", 7L);
        BookRequest deleted = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Old Book", 100, null, null);
        ReflectionTestUtils.setField(deleted, "id", 4L);
        deleted.setDeleted(true);

        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findAll()).thenReturn(List.of(deleted));
        when(noteRepository.findAll()).thenReturn(List.of());
        when(eventRepository.findAll()).thenReturn(List.of());
        when(notificationRepository.findAll()).thenReturn(List.of());

        String json = backupService.buildBackupJson();

        assertTrue(json.contains("\"bookTitle\" : \"Old Book\""));
        assertTrue(json.contains("\"deleted\" : true"));
    }

    @Test
    void backupFilename_format() {
        assertEquals("pustakala-backup-20261204-1430.json",
                BackupService.backupFilename(LocalDateTime.of(2026, 12, 4, 14, 30)));
    }
}
