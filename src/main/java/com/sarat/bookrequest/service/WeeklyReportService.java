package com.sarat.bookrequest.service;

import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Monday-morning summary email to the admin(s): what was completed in
 * the last 7 days, what is still open, the longest-waiting requests
 * and anything overdue. Skipped silently when mail is not configured.
 */
@Service
public class WeeklyReportService {

    private static final Logger log = LoggerFactory.getLogger(WeeklyReportService.class);

    private final BookRequestRepository requestRepository;
    private final AppUserRepository userRepository;
    private final EmailService emailService;
    private final String fallbackAdminEmail;

    public WeeklyReportService(BookRequestRepository requestRepository,
                               AppUserRepository userRepository,
                               EmailService emailService,
                               @Value("${admin.email:}") String fallbackAdminEmail) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.fallbackAdminEmail = fallbackAdminEmail;
    }

    @Scheduled(cron = "0 0 8 * * MON", zone = "America/Chicago")
    public void sendWeeklyReport() {
        try {
            List<AppUser> admins = userRepository.findByRole(Role.ADMIN);
            List<String> recipients = admins.stream()
                    .map(AppUser::getEmail)
                    .filter(e -> e != null && !e.isBlank())
                    .toList();
            if (recipients.isEmpty() && fallbackAdminEmail != null
                    && !fallbackAdminEmail.isBlank()) {
                recipients = List.of(fallbackAdminEmail);
            }
            if (recipients.isEmpty()) {
                log.info("Weekly report: no admin email available, skipping.");
                return;
            }
            String body = buildReport();
            String subject = "Pustakala Nestalu — weekly summary ("
                    + LocalDate.now() + ")";
            for (String to : recipients) {
                emailService.sendEmail(to, subject, body);
            }
        } catch (Exception e) {
            log.warn("Weekly report failed: {}", e.getMessage());
        }
    }

    String buildReport() {
        List<BookRequest> all = requestRepository.findAll().stream()
                .filter(r -> !r.isDeleted())
                .toList();
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);
        LocalDateTime now = LocalDateTime.now();

        List<BookRequest> completedThisWeek = all.stream()
                .filter(r -> r.getStatus() == RequestStatus.COMPLETED
                        && r.getCompletedDate() != null
                        && !r.getCompletedDate().isBefore(weekAgo))
                .toList();
        List<BookRequest> newThisWeek = all.stream()
                .filter(r -> !r.getRequestDate().isBefore(weekAgo))
                .toList();
        List<BookRequest> open = all.stream()
                .filter(r -> r.getStatus() == RequestStatus.NEW
                        || r.getStatus() == RequestStatus.IN_PROGRESS
                        || r.getStatus() == RequestStatus.OCR
                        || r.getStatus() == RequestStatus.TRANSLATION
                        || r.getStatus() == RequestStatus.PDF_GENERATION)
                .toList();
        List<BookRequest> waitingLongest = open.stream()
                .sorted(Comparator.comparing(BookRequest::getRequestDate))
                .limit(5)
                .toList();
        List<BookRequest> overdue = open.stream()
                .filter(r -> r.getDueDate() != null && r.getDueDate().isBefore(now))
                .sorted(Comparator.comparing(BookRequest::getDueDate))
                .toList();
        long pendingPages = open.stream()
                .filter(r -> r.getMergedIntoId() == null)
                .mapToLong(r -> Math.max(0,
                        (r.getPagesRequested() == null ? 0 : r.getPagesRequested())
                                - r.getPagesDelivered()))
                .sum();

        StringBuilder sb = new StringBuilder();
        sb.append("Pustakala Nestalu — weekly summary\n");
        sb.append("==================================\n\n");
        sb.append("Completed in the last 7 days: ").append(completedThisWeek.size()).append("\n");
        for (BookRequest r : completedThisWeek) {
            sb.append("  - ").append(r.getBookTitle())
                    .append(" (").append(r.getPersonName()).append(")\n");
        }
        sb.append("\nNew requests in the last 7 days: ").append(newThisWeek.size()).append("\n");
        sb.append("Still open: ").append(open.size())
                .append(" (").append(pendingPages).append(" pages pending)\n");
        sb.append("  Not started: ")
                .append(count(open, RequestStatus.NEW))
                .append(", In progress: ").append(count(open, RequestStatus.IN_PROGRESS))
                .append(", OCR: ").append(count(open, RequestStatus.OCR))
                .append(", Translation: ").append(count(open, RequestStatus.TRANSLATION))
                .append(", PDF Generation: ").append(count(open, RequestStatus.PDF_GENERATION))
                .append("\n");

        sb.append("\nWaiting longest:\n");
        if (waitingLongest.isEmpty()) {
            sb.append("  (none)\n");
        }
        for (BookRequest r : waitingLongest) {
            long days = java.time.Duration.between(r.getRequestDate(), now).toDays();
            sb.append("  - ").append(r.getBookTitle())
                    .append(" (").append(r.getPersonName()).append(") — ")
                    .append(days).append(" days\n");
        }

        sb.append("\nOverdue (past due date): ").append(overdue.size()).append("\n");
        for (BookRequest r : overdue) {
            sb.append("  - ").append(r.getBookTitle())
                    .append(" (").append(r.getPersonName()).append(") — due ")
                    .append(r.getDueDate().toLocalDate()).append("\n");
        }

        sb.append("\nTotal requests: ").append(all.size())
                .append(", completed overall: ")
                .append(all.stream().filter(r -> r.getStatus() == RequestStatus.COMPLETED).count())
                .append("\n\n— Pustakala Nestalu\n");
        return sb.toString();
    }

    private long count(List<BookRequest> requests, RequestStatus status) {
        return requests.stream().filter(r -> r.getStatus() == status).count();
    }
}
