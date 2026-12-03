package com.sarat.bookrequest.service;

import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WeeklyReportServiceTest {

    @Mock
    private BookRequestRepository requestRepository;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private EmailService emailService;

    private WeeklyReportService reportService;
    private AppUser admin;
    private AppUser user;

    @BeforeEach
    void setUp() {
        reportService = new WeeklyReportService(
                requestRepository, userRepository, emailService, "");
        admin = new AppUser("admin", "Admin", "admin@example.com", "hash", Role.ADMIN);
        user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
    }

    @Test
    void sendWeeklyReport_emailsAdminsWithSummary() {
        BookRequest done = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Gitagovinda", 300, null, null);
        done.setStatus(RequestStatus.COMPLETED);
        done.setCompletedDate(LocalDateTime.now().minusDays(1));
        done.setPagesDelivered(300);
        BookRequest open = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Devi Bhagavatam", 200, null, null);
        open.setStatus(RequestStatus.IN_PROGRESS);
        open.setDueDate(LocalDateTime.now().minusDays(3));
        when(requestRepository.findAll()).thenReturn(List.of(done, open));
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of(admin));

        reportService.sendWeeklyReport();

        verify(emailService).sendEmail(eq("admin@example.com"),
                contains("weekly summary"), contains("Gitagovinda"));
        String body = reportService.buildReport();
        assertTrue(body.contains("Devi Bhagavatam"));
        assertTrue(body.contains("Overdue"));
    }
}
