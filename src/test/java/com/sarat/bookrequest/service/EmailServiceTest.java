package com.sarat.bookrequest.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EmailServiceTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender mailSender;

    @Test
    void sendTestEmail_success() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "");

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.startsWith("Test email sent to admin@example.com"));
        verify(mailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendTestEmail_notConfigured() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "");

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.contains("not configured"));
    }

    @Test
    void sendTestEmail_smtpFailureReported() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        doThrow(new MailAuthenticationException("535 Username and Password not accepted"))
                .when(mailSender).send(any(SimpleMailMessage.class));
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "");

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.startsWith("Sending failed:"));
        assertTrue(result.contains("535"));
    }

    @Test
    void sendTestEmail_brevoKeyWithoutFrom_notConfigured() {
        EmailService service = new EmailService(mailSenderProvider, "", "xkeysib-test");

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.contains("not configured"));
    }

    @Test
    void jsonEscape_escapesQuotesAndNewlines() {
        assertEquals("a\\\"b\\\\c\\nd", EmailService.jsonEscape("a\"b\\c\nd"));
    }
}
