package com.sarat.bookrequest.service;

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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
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

    @Mock
    private BookFileRepository fileRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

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

    @Test
    void restoreBackup_createsMissingUserWithTempPassword() {
        String json = """
                {"exportedAt":"2026-12-04T10:00:00",
                 "users":[{"id":7,"loginId":"ram","displayName":"Ram Kumar",
                   "email":"ram@example.com","role":"USER","enabled":true,
                   "mustChangePassword":false,"createdAt":"2026-12-01T09:00:00"}],
                 "requests":[],"notes":[],"events":[],"notifications":[]}
                """;
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-temp");
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = backupService.restoreBackup(json);

        assertEquals(1, result.usersCreated());
        assertEquals(0, result.usersUpdated());
        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        assertEquals("ram", captor.getValue().getLoginId());
        assertTrue(captor.getValue().isMustChangePassword());
        assertEquals("encoded-temp", captor.getValue().getPasswordHash());
    }

    @Test
    void restoreBackup_updatesExistingRequestAndKeepsUserPassword() {
        AppUser existingUser = new AppUser("ram", "Old Name", "old@example.com",
                "keep-this-hash", Role.USER);
        ReflectionTestUtils.setField(existingUser, "id", 7L);
        BookRequest existing = new BookRequest(existingUser, "Ram Kumar", "ram@example.com",
                "Gitagovinda", 300, null, null);
        ReflectionTestUtils.setField(existing, "id", 3L);
        String json = """
                {"exportedAt":"2026-12-04T10:00:00",
                 "users":[{"id":7,"loginId":"ram","displayName":"Ram Kumar",
                   "email":"ram@example.com","role":"USER","enabled":true,
                   "mustChangePassword":false,"createdAt":"2026-12-01T09:00:00"}],
                 "requests":[{"id":3,"userId":7,"requesterLoginId":"ram",
                   "personName":"Ram Kumar","email":"ram@example.com",
                   "bookTitle":"Gitagovinda","requestDate":"2026-12-01T09:00:00",
                   "pagesRequested":300,"pagesDelivered":120,"bookLink":null,
                   "notes":null,"status":"OCR","priority":false,
                   "completedDate":null,"dueDate":null,"coverImageUrl":null,
                   "category":null,"language":null,"generatedBookName":null,
                   "deleted":false,"createdAt":"2026-12-01T09:00:00",
                   "updatedAt":"2026-12-02T09:00:00"}],
                 "notes":[],"events":[],"notifications":[]}
                """;
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(existingUser));
        when(requestRepository.findById(3L)).thenReturn(Optional.of(existing));
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepository.save(any(BookRequest.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        var result = backupService.restoreBackup(json);

        assertEquals(0, result.usersCreated());
        assertEquals(1, result.usersUpdated());
        assertEquals(0, result.requestsCreated());
        assertEquals(1, result.requestsUpdated());
        // The existing password is never overwritten by a restore.
        assertEquals("keep-this-hash", existingUser.getPasswordHash());
        assertEquals("Ram Kumar", existingUser.getDisplayName());
        assertEquals(120, existing.getPagesDelivered());
        assertEquals(RequestStatus.OCR, existing.getStatus());
    }

    @Test
    void restoreBackup_rejectsMalformedFile() {
        assertThrows(BadRequestException.class,
                () -> backupService.restoreBackup("not json"));
        assertThrows(BadRequestException.class,
                () -> backupService.restoreBackup("{}"));
        assertThrows(BadRequestException.class,
                () -> backupService.restoreBackup(
                        "{\"exportedAt\":\"2026-12-04T10:00:00\",\"users\":[]}"));
    }

    @Test
    void buildBackupJson_includesBookFiles() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "h", Role.USER);
        ReflectionTestUtils.setField(user, "id", 7L);
        BookRequest request = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Gitagovinda", 300, null, null);
        ReflectionTestUtils.setField(request, "id", 3L);
        request.setAssigneeId(9L);
        BookFile file = new BookFile(3L, "Part 1", "https://example.com/p1.pdf");
        ReflectionTestUtils.setField(file, "id", 55L);

        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findAll()).thenReturn(List.of(request));
        when(noteRepository.findAll()).thenReturn(List.of());
        when(eventRepository.findAll()).thenReturn(List.of());
        when(notificationRepository.findAll()).thenReturn(List.of());
        when(fileRepository.findAll()).thenReturn(List.of(file));

        String json = backupService.buildBackupJson();

        assertTrue(json.contains("\"files\""));
        assertTrue(json.contains("\"label\" : \"Part 1\""));
        assertTrue(json.contains("\"url\" : \"https://example.com/p1.pdf\""));
        assertTrue(json.contains("\"assigneeId\" : 9"));
    }

    @Test
    void restoreBackup_restoresBookFilesWithRemappedRequestId() {
        AppUser existingUser = new AppUser("ram", "Ram Kumar", "ram@example.com",
                "keep-this-hash", Role.USER);
        ReflectionTestUtils.setField(existingUser, "id", 7L);
        String json = """
                {"exportedAt":"2026-12-04T10:00:00",
                 "users":[{"id":7,"loginId":"ram","displayName":"Ram Kumar",
                   "email":"ram@example.com","role":"USER","enabled":true,
                   "mustChangePassword":false,"createdAt":"2026-12-01T09:00:00"}],
                 "requests":[{"id":3,"userId":7,"requesterLoginId":"ram",
                   "personName":"Ram Kumar","email":"ram@example.com",
                   "bookTitle":"Gitagovinda","requestDate":"2026-12-01T09:00:00",
                   "pagesRequested":300,"pagesDelivered":0,"bookLink":null,
                   "notes":null,"status":"NEW","priority":false,
                   "completedDate":null,"dueDate":null,"coverImageUrl":null,
                   "category":null,"language":null,"generatedBookName":null,
                   "deleted":false,"createdAt":"2026-12-01T09:00:00",
                   "updatedAt":"2026-12-02T09:00:00"}],
                 "notes":[],"events":[],"notifications":[],
                 "files":[{"id":55,"requestId":3,"label":"Part 1",
                   "url":"https://example.com/p1.pdf",
                   "createdAt":"2026-12-02T10:00:00"}]}
                """;
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(existingUser));
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));
        when(requestRepository.findById(3L)).thenReturn(Optional.empty());
        when(requestRepository.save(any(BookRequest.class))).thenAnswer(inv -> {
            BookRequest saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 99L);
            return saved;
        });
        when(fileRepository.save(any(BookFile.class))).thenAnswer(inv -> inv.getArgument(0));

        var result = backupService.restoreBackup(json);

        assertEquals(1, result.requestsCreated());
        assertEquals(1, result.files());
        ArgumentCaptor<BookFile> captor = ArgumentCaptor.forClass(BookFile.class);
        verify(fileRepository).save(captor.capture());
        // The file's requestId is remapped to the freshly created request.
        assertEquals(99L, captor.getValue().getRequestId());
        assertEquals("Part 1", captor.getValue().getLabel());
        assertEquals("https://example.com/p1.pdf", captor.getValue().getUrl());
    }
}
