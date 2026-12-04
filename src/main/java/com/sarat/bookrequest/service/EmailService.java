package com.sarat.bookrequest.service;

import com.sarat.bookrequest.model.BookFile;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.repository.BookFileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * Sends notification emails (completion, status change, admin note).
 * Mail is optional: if neither SMTP (MAIL_HOST / MAIL_FROM) nor the
 * Brevo HTTPS API (BREVO_API_KEY) is configured, sends are skipped
 * (logged), so the app runs fine without mail.
 *
 * Brevo is preferred when its key is set: some hosts (e.g. Render's
 * free tier) block outbound SMTP ports, while the Brevo API works
 * over HTTPS (port 443).
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;
    private final String brevoApiKey;
    private final BookFileRepository fileRepository;
    private final HttpClient httpClient;

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                        @Value("${app.mail.from:}") String fromAddress,
                        @Value("${app.mail.brevo-api-key:}") String brevoApiKey,
                        BookFileRepository fileRepository) {
        this.mailSenderProvider = mailSenderProvider;
        // Trim: env vars pasted into dashboards often carry stray spaces.
        this.fromAddress = fromAddress == null ? null : fromAddress.trim();
        this.brevoApiKey = brevoApiKey == null ? null : brevoApiKey.trim();
        this.fileRepository = fileRepository;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    boolean brevoConfigured() {
        return brevoApiKey != null && !brevoApiKey.isBlank();
    }

    boolean mailConfigured() {
        return fromAddress != null && !fromAddress.isBlank()
                && (brevoConfigured() || mailSenderProvider.getIfAvailable() != null);
    }

    /**
     * Deliver one plain-text email via Brevo (preferred) or SMTP.
     * Returns null on success, otherwise a human-readable error.
     */
    String deliver(String to, String subject, String body) {
        if (to == null || to.isBlank()) {
            return "No recipient email address.";
        }
        if (fromAddress == null || fromAddress.isBlank()) {
            return "MAIL_FROM is not set on the server.";
        }
        if (brevoConfigured()) {
            return sendViaBrevo(to, subject, body);
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            return "Mail is not configured (set BREVO_API_KEY, or MAIL_HOST + MAIL_FROM).";
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            return null;
        } catch (Exception e) {
            return e.getMessage();
        }
    }

    private String sendViaBrevo(String to, String subject, String body) {
        try {
            String json = "{\"sender\":{\"email\":\"" + jsonEscape(fromAddress) + "\"},"
                    + "\"to\":[{\"email\":\"" + jsonEscape(to) + "\"}],"
                    + "\"subject\":\"" + jsonEscape(subject) + "\","
                    + "\"textContent\":\"" + jsonEscape(body) + "\"}";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", brevoApiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                return null;
            }
            return "Brevo API error (HTTP " + response.statusCode() + "): " + response.body();
        } catch (Exception e) {
            return "Brevo send failed: " + e.getMessage();
        }
    }

    static String jsonEscape(String s) {
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }

    /** Generic plain-text email; silently skipped when mail is not configured. */
    @Async
    public void sendEmail(String to, String subject, String body) {
        if (!mailConfigured()) {
            log.info("Mail not configured; skipping email '{}' to {}", subject, to);
            return;
        }
        String error = deliver(to, subject, body);
        if (error == null) {
            log.info("Email '{}' sent to {}", subject, to);
        } else {
            log.warn("Could not send email '{}' to {}: {}", subject, to, error);
        }
    }

    /**
     * Synchronous test send for the admin "Send test email" button.
     * Returns a human-readable result: success, not-configured, or the
     * exact send error so setup problems are visible in the UI
     * instead of only in server logs.
     */
    public String sendTestEmail(String to) {
        if (!mailConfigured()) {
            return "Mail is not configured on the server "
                    + "(set BREVO_API_KEY, or MAIL_HOST + MAIL_FROM).";
        }
        if (to == null || to.isBlank()) {
            return "No recipient email address is available for the test.";
        }
        String error = deliver(to, "Pustakala Nestalu — test email",
                "Namaste,\n\n"
                        + "This is a test email from Pustakala Nestalu. "
                        + "If you received it, email notifications (status changes, "
                        + "admin notes, completions) are working.\n\n"
                        + "— Pustakala Nestalu\n");
        if (error == null) {
            log.info("Test email sent to {}", to);
            return "Test email sent to " + to + ". Check the inbox (and spam folder).";
        }
        log.warn("Test email to {} failed: {}", to, error);
        return "Sending failed: " + error;
    }

    /** Notify the requester that the admin left a note on their book. */
    @Async
    public void sendNoteEmail(BookRequest request, String noteText) {
        String subject = "Pustakala Nestalu: new note on \"" + request.getBookTitle() + "\"";
        String body = "Namaste " + request.getPersonName() + ",\n\n"
                + "The admin has left a note on your book request \""
                + request.getBookTitle() + "\":\n\n"
                + "\"" + noteText + "\"\n\n"
                + "You can see it on the Pustakala Nestalu website under "
                + "\"My Requests\" → \"Admin Notes\".\n\n"
                + "— Pustakala Nestalu\n";
        sendEmail(request.getEmail(), subject, body);
    }

    /** Notify the requester that their book's status changed. */
    @Async
    public void sendStatusEmail(BookRequest request, String oldStatus, String newStatus) {
        String subject = "Pustakala Nestalu: \"" + request.getBookTitle()
                + "\" is now " + newStatus;
        String body = "Namaste " + request.getPersonName() + ",\n\n"
                + "Your book request \"" + request.getBookTitle()
                + "\" has moved from " + oldStatus + " to " + newStatus + ".\n"
                + "Pages delivered so far: " + request.getPagesDelivered()
                + (request.getPagesRequested() != null
                        ? " of " + request.getPagesRequested() : "") + ".\n\n"
                + "You can follow the progress on the Pustakala Nestalu website "
                + "under \"My Requests\".\n\n"
                + "— Pustakala Nestalu\n";
        sendEmail(request.getEmail(), subject, body);
    }

    @Async
    public void sendCompletionEmail(BookRequest request) {
        try {
            if (!mailConfigured()) {
                log.info("Mail not configured; skipping completion email for request {}",
                        request.getId());
                return;
            }
            String to = request.getEmail();
            if (to == null || to.isBlank()) {
                return;
            }
            StringBuilder body = new StringBuilder();
            body.append("Namaste ").append(request.getPersonName()).append(",\n\n");
            body.append("Your book request \"").append(request.getBookTitle())
                    .append("\" has been completed on Pustakala Nestalu.\n");
            if (request.getBookLink() != null && !request.getBookLink().isBlank()) {
                body.append("\nBook link: ").append(request.getBookLink()).append("\n");
            }
            // Attached files (Part 1 / Part 2 / ...), oldest first.
            List<BookFile> files = request.getId() == null ? null
                    : fileRepository.findByRequestIdOrderByCreatedAtAsc(request.getId());
            if (files != null) {
                for (BookFile file : files) {
                    body.append("\n").append(file.getLabel()).append(": ")
                            .append(file.getUrl()).append("\n");
                }
            }
            if (request.getGeneratedBookName() != null
                    && !request.getGeneratedBookName().isBlank()) {
                body.append("\nGenerated book name: ")
                        .append(request.getGeneratedBookName()).append("\n");
            }
            body.append("\nPages delivered: ").append(request.getPagesDelivered());
            if (request.getPagesRequested() != null) {
                body.append(" of ").append(request.getPagesRequested());
            }
            body.append("\n\nThank you,\nPustakala Nestalu\n");
            String error = deliver(to,
                    "Your book request is completed: " + request.getBookTitle(),
                    body.toString());
            if (error == null) {
                log.info("Completion email sent for request {} to {}", request.getId(), to);
            } else {
                log.warn("Could not send completion email for request {}: {}",
                        request.getId(), error);
            }
        } catch (Exception e) {
            // Never fail the request update because of mail problems.
            log.warn("Could not send completion email for request {}: {}",
                    request.getId(), e.getMessage());
        }
    }
}
