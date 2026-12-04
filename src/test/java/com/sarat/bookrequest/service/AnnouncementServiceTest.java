package com.sarat.bookrequest.service;

import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnnouncementServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private EmailService emailService;

    @InjectMocks
    private AnnouncementService announcementService;

    private AppUser user(String loginId, String email) {
        return new AppUser(loginId, loginId, email, "hash", Role.USER);
    }

    @Test
    void sendAnnouncement_sendsToEnabledUsers_dedupesAndSkipsBlankEmails() {
        when(userRepository.findByRoleAndEnabledTrue(Role.USER)).thenReturn(List.of(
                user("ram", "ram@example.com"),
                user("ram2", "RAM@example.com"),
                user("blank", "  "),
                user("sita", "sita@example.com")));

        int sent = announcementService.sendAnnouncement("Hello", "Message body");

        assertEquals(2, sent);
        verify(userRepository).findByRoleAndEnabledTrue(Role.USER);
        verify(emailService).sendEmail(eq("ram@example.com"), eq("Hello"), eq("Message body"));
        verify(emailService).sendEmail(eq("sita@example.com"), eq("Hello"), eq("Message body"));
        verify(emailService, times(2)).sendEmail(anyString(), anyString(), anyString());
    }

    @Test
    void sendAnnouncement_blankSubject_throws() {
        assertThrows(BadRequestException.class,
                () -> announcementService.sendAnnouncement("  ", "Body"));
        verify(emailService, never()).sendEmail(anyString(), anyString(), anyString());
    }

    @Test
    void sendAnnouncement_blankBody_throws() {
        assertThrows(BadRequestException.class,
                () -> announcementService.sendAnnouncement("Subject", null));
        verify(emailService, never()).sendEmail(anyString(), anyString(), anyString());
    }
}
