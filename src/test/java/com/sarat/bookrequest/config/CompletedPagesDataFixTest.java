package com.sarat.bookrequest.config;

import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompletedPagesDataFixTest {

    @Mock
    private BookRequestRepository requestRepository;

    @InjectMocks
    private CompletedPagesDataFix dataFix;

    @Test
    void run_fillsDeliveredForCompletedWithZeroDelivered() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        BookRequest stale = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Skanda Puranam", 22500, null, null);
        stale.setStatus(RequestStatus.COMPLETED);
        BookRequest noPages = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Unknown Pages", null, null, null);
        noPages.setStatus(RequestStatus.COMPLETED);
        when(requestRepository.findByStatusAndPagesDelivered(RequestStatus.COMPLETED, 0))
                .thenReturn(List.of(stale, noPages));

        dataFix.run();

        assertEquals(22500, stale.getPagesDelivered());
        assertEquals(0, noPages.getPagesDelivered());
        verify(requestRepository).save(stale);
    }
}
