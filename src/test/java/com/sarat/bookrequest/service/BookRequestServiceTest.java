package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.AdminBookRequestResponse;
import com.sarat.bookrequest.dto.BookRequestResponse;
import com.sarat.bookrequest.dto.CreateBookRequestRequest;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.junit.jupiter.api.BeforeEach;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookRequestServiceTest {

    @Mock
    private BookRequestRepository requestRepository;

    @InjectMocks
    private BookRequestService requestService;

    private AppUser user;

    @BeforeEach
    void setUp() {
        user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        ReflectionTestUtils.setField(user, "id", 7L);
        when(requestRepository.save(any(BookRequest.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private BookRequest sampleRequest(Integer pagesRequested) {
        return new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Gitagovinda", pagesRequested, "https://example.com/book", "Telugu please");
    }

    @Test
    void createRequest_startsNewWithZeroDelivered() {
        BookRequestResponse response = requestService.createRequest(user,
                new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, "https://example.com/book", "Telugu please"));

        assertEquals("NEW", response.status());
        assertEquals(0, response.pagesDelivered());
        assertEquals(300, response.pagesRequested());
        assertNotNull(response.requestDate());
        assertNull(response.completedDate());
    }

    @Test
    void myRequests_queriesOnlyCallersRequests() {
        BookRequest mine = sampleRequest(100);
        when(requestRepository.findByUserIdOrderByCreatedAtDesc(eq(user.getId())))
                .thenReturn(List.of(mine));

        List<BookRequestResponse> result = requestService.myRequests(user);

        assertEquals(1, result.size());
        verify(requestRepository).findByUserIdOrderByCreatedAtDesc(user.getId());
    }

    @Test
    void allRequests_usesOldestFirstQueue() {
        when(requestRepository.findAllByOrderByCreatedAtAsc())
                .thenReturn(List.of(sampleRequest(10), sampleRequest(20)));

        List<AdminBookRequestResponse> result = requestService.allRequests();

        assertEquals(2, result.size());
        assertEquals("ram", result.get(0).requesterLoginId());
        verify(requestRepository).findAllByOrderByCreatedAtAsc();
    }

    @Test
    void updateStatus_toCompleted_setsCompletedDate() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.COMPLETED);

        assertEquals("COMPLETED", response.status());
        assertNotNull(response.completedDate());
    }

    @Test
    void updateStatus_completedAgain_keepsOriginalCompletedDate() {
        BookRequest request = sampleRequest(300);
        LocalDateTime original = LocalDateTime.of(2026, 1, 1, 10, 0);
        request.setStatus(RequestStatus.COMPLETED);
        request.setCompletedDate(original);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.COMPLETED);

        assertEquals(original, response.completedDate());
    }

    @Test
    void updateStatus_awayFromCompleted_clearsCompletedDate() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.COMPLETED);
        request.setCompletedDate(LocalDateTime.now());
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.IN_PROGRESS);

        assertEquals("IN_PROGRESS", response.status());
        assertNull(response.completedDate());
    }

    @Test
    void updateStatus_unknownId_throwsNotFound() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> requestService.updateStatus(99L, RequestStatus.REJECTED));
    }

    @Test
    void updatePagesDelivered_withinBounds_ok() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updatePagesDelivered(1L, 120);

        assertEquals(120, response.pagesDelivered());
    }

    @Test
    void updatePagesDelivered_aboveRequested_throwsBadRequest() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class,
                () -> requestService.updatePagesDelivered(1L, 301));
    }

    @Test
    void updatePagesDelivered_negative_throwsBadRequest() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class,
                () -> requestService.updatePagesDelivered(1L, -1));
    }

    @Test
    void updatePagesDelivered_noRequestedLimit_ok() {
        BookRequest request = sampleRequest(null);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updatePagesDelivered(1L, 500);

        assertEquals(500, response.pagesDelivered());
    }
}
