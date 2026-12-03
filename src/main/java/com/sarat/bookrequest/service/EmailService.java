package com.sarat.bookrequest.service;

import com.sarat.bookrequest.model.BookRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Sends the "your book is ready" email when a request is completed.
 * Mail is optional: if MAIL_HOST / MAIL_FROM are not configured the
 * send is skipped (logged), so the app runs fine without SMTP.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;

    public EmailService(ObjectProvider<JavaMailSender> mailSenderProvider,
                        @Value("${app.mail.from:}") String fromAddress) {
        this.mailSenderProvider = mailSenderProvider;
        this.fromAddress = fromAddress;
    }

    /** Generic plain-text email; silently skipped when mail is not configured. */
    @Async
    public void sendEmail(String to, String subject, String body) {
        try {
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            if (sender == null || fromAddress == null || fromAddress.isBlank()
                    || to == null || to.isBlank()) {
                log.info("Mail not configured; skipping email '{}' to {}", subject, to);
                return;
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(to);
            message.setSubject(subject);
            message.setText(body);
            sender.send(message);
            log.info("Email '{}' sent to {}", subject, to);
        } catch (Exception e) {
            log.warn("Could not send email '{}' to {}: {}", subject, to, e.getMessage());
        }
    }

    /**
     * Synchronous test send for the admin "Send test email" button.
     * Returns a human-readable result: success, not-configured, or the
     * SMTP error (e.g. bad app password) so setup problems are visible
     * in the UI instead of only in server logs.
     */
    public String sendTestEmail(String to) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null || fromAddress == null || fromAddress.isBlank()) {
            return "Mail is not configured on the server "
                    + "(MAIL_HOST / MAIL_FROM environment variables are missing).";
        }
        if (to == null || to.isBlank()) {
            return "No recipient email address is available for the test.";
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(to);
            message.setSubject("Pustakala Nestalu — test email");
            message.setText("Namaste,\n\n"
                    + "This is a test email from Pustakala Nestalu. "
                    + "If you received it, email notifications (status changes, "
                    + "admin notes, completions) are working.\n\n"
                    + "— Pustakala Nestalu\n");
            sender.send(message);
            log.info("Test email sent to {}", to);
            return "Test email sent to " + to + ". Check the inbox (and spam folder).";
        } catch (Exception e) {
            log.warn("Test email to {} failed: {}", to, e.getMessage());
            return "Sending failed: " + e.getMessage();
        }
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
            JavaMailSender sender = mailSenderProvider.getIfAvailable();
            if (sender == null || fromAddress == null || fromAddress.isBlank()) {
                log.info("Mail not configured; skipping completion email for request {}",
                        request.getId());
                return;
            }
            String to = request.getEmail();
            if (to == null || to.isBlank()) {
                return;
            }
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromAddress);
            message.setTo(to);
            message.setSubject("Your book request is completed: " + request.getBookTitle());
            StringBuilder body = new StringBuilder();
            body.append("Namaste ").append(request.getPersonName()).append(",\n\n");
            body.append("Your book request \"").append(request.getBookTitle())
                    .append("\" has been completed on Pustakala Nestalu.\n");
            if (request.getBookLink() != null && !request.getBookLink().isBlank()) {
                body.append("\nBook link: ").append(request.getBookLink()).append("\n");
            }
            body.append("\nPages delivered: ").append(request.getPagesDelivered());
            if (request.getPagesRequested() != null) {
                body.append(" of ").append(request.getPagesRequested());
            }
            body.append("\n\nThank you,\nPustakala Nestalu\n");
            message.setText(body.toString());
            sender.send(message);
            log.info("Completion email sent for request {} to {}", request.getId(), to);
        } catch (Exception e) {
            // Never fail the request update because of mail problems.
            log.warn("Could not send completion email for request {}: {}",
                    request.getId(), e.getMessage());
        }
    }
}
