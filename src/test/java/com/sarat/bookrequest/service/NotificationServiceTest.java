package com.sarat.bookrequest.service;

import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AdminNotification;
import com.sarat.bookrequest.repository.AdminNotificationRepository;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    @Mock
    private AdminNotificationRepository notificationRepository;

    @InjectMocks
    private NotificationService notificationService;

    private AdminNotification sample(String type, String message) {
        AdminNotification n = new AdminNotification(
                type, message, 42L, "Gitagovinda", "Ram Kumar");
        ReflectionTestUtils.setField(n, "createdAt",
                LocalDateTime.of(2026, 12, 3, 17, 0));
        return n;
    }

    @Test
    void notify_savesUnreadNotification() {
        notificationService.notify(NotificationService.NEW_REQUEST,
                "Ram Kumar requested \"Gitagovinda\"", 42L, "Gitagovinda", "Ram Kumar");

        var captor = org.mockito.ArgumentCaptor.forClass(AdminNotification.class);
        verify(notificationRepository).save(captor.capture());
        AdminNotification saved = captor.getValue();
        assertEquals("NEW_REQUEST", saved.getType());
        assertEquals("Ram Kumar requested \"Gitagovinda\"", saved.getMessage());
        assertEquals(42L, saved.getRequestId());
        assertEquals("Gitagovinda", saved.getBookTitle());
        assertEquals("Ram Kumar", saved.getActorName());
        assertFalse(saved.isReadFlag());
    }

    @Test
    void list_mapsNewestFirstWithReadFlag() {
        AdminNotification a = sample(NotificationService.NOTE_REPLY, "reply");
        ReflectionTestUtils.setField(a, "id", 2L);
        AdminNotification b = sample(NotificationService.NEW_REQUEST, "new");
        ReflectionTestUtils.setField(b, "id", 1L);
        b.setReadFlag(true);
        when(notificationRepository.findTop50ByOrderByCreatedAtDesc())
                .thenReturn(List.of(a, b));

        var result = notificationService.list();

        assertEquals(2, result.size());
        assertEquals(2L, result.get(0).id());
        assertEquals("NOTE_REPLY", result.get(0).type());
        assertFalse(result.get(0).read());
        assertEquals(1L, result.get(1).id());
        assertTrue(result.get(1).read());
        assertEquals("Ram Kumar", result.get(0).actorName());
    }

    @Test
    void unreadCount_delegatesToRepository() {
        when(notificationRepository.countByReadFlagFalse()).thenReturn(3L);

        assertEquals(3L, notificationService.unreadCount());
    }

    @Test
    void markRead_setsReadFlagAndSaves() {
        AdminNotification n = sample(NotificationService.NEW_REQUEST, "new");
        ReflectionTestUtils.setField(n, "id", 5L);
        when(notificationRepository.findById(5L)).thenReturn(Optional.of(n));
        when(notificationRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var result = notificationService.markRead(5L);

        assertTrue(n.isReadFlag());
        assertTrue(result.read());
        verify(notificationRepository).save(n);
    }

    @Test
    void markRead_unknownId_throwsNotFound() {
        when(notificationRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> notificationService.markRead(99L));
    }

    @Test
    void markAllRead_marksEveryUnreadAndReturnsCount() {
        AdminNotification a = sample(NotificationService.NEW_REQUEST, "a");
        AdminNotification b = sample(NotificationService.NOTE_REPLY, "b");
        when(notificationRepository.findByReadFlagFalse()).thenReturn(List.of(a, b));

        int marked = notificationService.markAllRead();

        assertEquals(2, marked);
        assertTrue(a.isReadFlag());
        assertTrue(b.isReadFlag());
        verify(notificationRepository).saveAll(List.of(a, b));
    }
}
