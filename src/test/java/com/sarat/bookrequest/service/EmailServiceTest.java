package com.sarat.bookrequest.service;

import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookFile;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.BookFileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

    @Mock
    private BookFileRepository fileRepository;

    @Test
    void sendTestEmail_success() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "", fileRepository);

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.startsWith("Test email sent to admin@example.com"));
        verify(mailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendTestEmail_notConfigured() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(null);
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "", fileRepository);

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.contains("not configured"));
    }

    @Test
    void sendTestEmail_smtpFailureReported() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        doThrow(new MailAuthenticationException("535 Username and Password not accepted"))
                .when(mailSender).send(any(SimpleMailMessage.class));
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "", fileRepository);

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.startsWith("Sending failed:"));
        assertTrue(result.contains("535"));
    }

    @Test
    void sendTestEmail_brevoKeyWithoutFrom_notConfigured() {
        EmailService service = new EmailService(mailSenderProvider, "", "xkeysib-test", fileRepository);

        String result = service.sendTestEmail("admin@example.com");

        assertTrue(result.contains("not configured"));
    }

    @Test
    void jsonEscape_escapesQuotesAndNewlines() {
        assertEquals("a\\\"b\\\\c\\nd", EmailService.jsonEscape("a\"b\\c\nd"));
    }

    @Test
    void sendCompletionEmail_includesGeneratedBookName() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "", fileRepository);
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        BookRequest request = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Gitagovinda", 300, "https://example.com/book", null);
        request.setGeneratedBookName("Gitagovinda-Telugu-OCR.pdf");

        service.sendCompletionEmail(request);

        ArgumentCaptor<SimpleMailMessage> captor =
                ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        assertTrue(captor.getValue().getText()
                .contains("Generated book name: Gitagovinda-Telugu-OCR.pdf"));
        assertTrue(captor.getValue().getText().contains("Book link: https://example.com/book"));
    }

    @Test
    void sendCompletionEmail_withoutGeneratedBookName_omitsLine() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "", fileRepository);
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        BookRequest request = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Gitagovinda", 300, null, null);

        service.sendCompletionEmail(request);

        ArgumentCaptor<SimpleMailMessage> captor =
                ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        assertFalse(captor.getValue().getText().contains("Generated book name:"));
    }

    @Test
    void sendCompletionEmail_listsBookLinkAndAttachedFiles() {
        when(mailSenderProvider.getIfAvailable()).thenReturn(mailSender);
        EmailService service = new EmailService(mailSenderProvider, "from@example.com", "", fileRepository);
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        BookRequest request = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Gitagovinda", 300, null, null);
        ReflectionTestUtils.setField(request, "id", 42L);
        request.setBookLink("https://example.com/full-book.pdf");
        when(fileRepository.findByRequestIdOrderByCreatedAtAsc(42L)).thenReturn(List.of(
                new BookFile(42L, "Part 1", "https://example.com/part1.pdf"),
                new BookFile(42L, "Part 2", "https://example.com/part2.pdf")));

        service.sendCompletionEmail(request);

        ArgumentCaptor<SimpleMailMessage> captor =
                ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        String text = captor.getValue().getText();
        assertTrue(text.contains("Book link: https://example.com/full-book.pdf"));
        assertTrue(text.contains("Part 1: https://example.com/part1.pdf"));
        assertTrue(text.contains("Part 2: https://example.com/part2.pdf"));
    }
}
