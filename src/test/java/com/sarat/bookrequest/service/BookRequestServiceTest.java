package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.AdminBookRequestResponse;
import com.sarat.bookrequest.dto.AdminCreateBookRequestRequest;
import com.sarat.bookrequest.dto.AdvanceRequest;
import com.sarat.bookrequest.dto.BatchCompleteRequest;
import com.sarat.bookrequest.dto.BookFileResponse;
import com.sarat.bookrequest.dto.BookRequestResponse;
import com.sarat.bookrequest.dto.BulkReassignRequest;
import com.sarat.bookrequest.dto.BulkUpdateRequest;
import com.sarat.bookrequest.dto.CreateBookFileRequest;
import com.sarat.bookrequest.dto.CreateBookRequestRequest;
import com.sarat.bookrequest.dto.MergeRequestsRequest;
import com.sarat.bookrequest.dto.PhaseStatResponse;
import com.sarat.bookrequest.dto.ProgressPoint;
import com.sarat.bookrequest.dto.ReassignAllRequest;
import com.sarat.bookrequest.exception.ConflictException;
import com.sarat.bookrequest.dto.UpdateBookRequestRequest;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AppSetting;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookFile;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestEvent;
import com.sarat.bookrequest.model.RequestNote;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppSettingRepository;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.BookFileRepository;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookRequestServiceTest {

    @Mock
    private BookRequestRepository requestRepository;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private EmailService emailService;

    @Mock
    private com.sarat.bookrequest.repository.RequestEventRepository eventRepository;

    @Mock
    private com.sarat.bookrequest.repository.RequestNoteRepository noteRepository;

    @Mock
    private NotificationService notificationService;

    @Mock
    private BookFileRepository fileRepository;

    @Mock
    private AppSettingRepository settingRepository;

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
                        "Gitagovinda", 300, "https://example.com/book", "Telugu please", null));

        assertEquals("NEW", response.status());
        assertEquals(0, response.pagesDelivered());
        assertEquals(300, response.pagesRequested());
        assertNotNull(response.requestDate());
        assertNull(response.completedDate());
    }

    @Test
    void myRequests_queriesOnlyCallersRequests() {
        BookRequest mine = sampleRequest(100);
        when(requestRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(eq(user.getId())))
                .thenReturn(List.of(mine));

        List<BookRequestResponse> result = requestService.myRequests(user);

        assertEquals(1, result.size());
        verify(requestRepository).findByUserIdAndDeletedFalseOrderByCreatedAtDesc(user.getId());
    }

    @Test
    void allRequests_usesPriorityFirstQueue() {
        when(requestRepository.findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc())
                .thenReturn(List.of(sampleRequest(10), sampleRequest(20)));

        List<AdminBookRequestResponse> result = requestService.allRequests();

        assertEquals(2, result.size());
        assertEquals("ram", result.get(0).requesterLoginId());
        verify(requestRepository).findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc();
    }

    @Test
    void allRequests_unassignedBook_hasNullAssigneeName() {
        // Regression: assigneeNames() returns Map.of() when nobody is assigned,
        // and Map.of().get(null) throws NPE — unassigned books must not break the list.
        when(requestRepository.findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc())
                .thenReturn(List.of(sampleRequest(10)));

        List<AdminBookRequestResponse> result = requestService.allRequests();

        assertEquals(1, result.size());
        assertNull(result.get(0).assigneeId());
        assertNull(result.get(0).assigneeName());
    }

    @Test
    void updateStatus_toCompleted_setsCompletedDate() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.COMPLETED);

        assertEquals("COMPLETED", response.status());
        assertNotNull(response.completedDate());
        assertEquals(300, response.pagesDelivered()); // auto-filled on completion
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
    void updateStatus_toOcr_setsStatusAndClearsCompletedDate() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.IN_PROGRESS);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.OCR);

        assertEquals("OCR", response.status());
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
    void updatePagesDelivered_aboveRequested_ok() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updatePagesDelivered(1L, 350);

        assertEquals(350, response.pagesDelivered());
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

    @Test
    void adminCreateRequest_defaultsToNewWithGivenUser() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, "https://example.com/book",
                        "Telugu please", null, null, null, null, null, null, null, null));

        assertEquals("NEW", response.status());
        assertEquals(0, response.pagesDelivered());
        assertEquals("ram", response.requesterLoginId());
        assertNull(response.completedDate());
    }

    @Test
    void adminCreateRequest_backfillKeepsDateProgressAndStatus() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, 120, null, null,
                        java.time.LocalDate.of(2026, 11, 15), RequestStatus.IN_PROGRESS, null, null, null, null, null, null));

        assertEquals("IN_PROGRESS", response.status());
        assertEquals(120, response.pagesDelivered());
        assertEquals(java.time.LocalDate.of(2026, 11, 15),
                response.requestDate().toLocalDate());
        assertNull(response.completedDate());
    }

    @Test
    void adminCreateRequest_completedUsesRequestDateAsCompletedDate() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, 300, null, null,
                        java.time.LocalDate.of(2026, 10, 1), RequestStatus.COMPLETED, null, null, null, null, null, null));

        assertEquals("COMPLETED", response.status());
        assertEquals(java.time.LocalDate.of(2026, 10, 1),
                response.completedDate().toLocalDate());
    }

    @Test
    void adminCreateRequest_unknownUser_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(99L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null, null, null, null, null)));
    }

    @Test
    void adminCreateRequest_deliveredAboveRequested_ok() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, 350, null, null, null, null, null, null, null, null, null, null));

        assertEquals(350, response.pagesDelivered());
    }

    @Test
    void importRequests_importsValidRowsWithDefaults() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        String csv = "loginId,bookTitle,pagesRequested,requestDate,status\n"
                + "ram,Gitagovinda,300,2026-11-15,IN_PROGRESS\n";

        var result = requestService.importRequests(csv);

        assertEquals(1, result.imported());
        assertEquals(0, result.failed());
        var captor = org.mockito.ArgumentCaptor.forClass(BookRequest.class);
        verify(requestRepository).save(captor.capture());
        BookRequest saved = captor.getValue();
        assertEquals("Ram Kumar", saved.getPersonName()); // defaulted from user
        assertEquals("ram@example.com", saved.getEmail()); // defaulted from user
        assertEquals(RequestStatus.IN_PROGRESS, saved.getStatus());
        assertEquals(java.time.LocalDate.of(2026, 11, 15),
                saved.getRequestDate().toLocalDate());
    }

    @Test
    void importRequests_reportsBadRowsAndImportsGoodOnes() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        when(userRepository.findByLoginId("ghost")).thenReturn(Optional.empty());
        String csv = "loginId,bookTitle,pagesRequested,pagesDelivered\n"
                + "ram,Gitagovinda,300,120\n"
                + "ghost,Unknown Book,100,0\n"
                + "ram,Over Delivered,100,101\n";

        var result = requestService.importRequests(csv);

        assertEquals(2, result.imported()); // over-delivery is allowed
        assertEquals(1, result.failed());
        assertEquals(3, result.errors().get(0).row()); // line 3 (header is line 1)
    }

    @Test
    void importRequests_quotedCommasAndFriendlyStatus() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        String csv = "loginId,bookTitle,notes,status\n"
                + "ram,\"Bhagavata, Part 1\",\"Telugu, please\",In Progress\n";

        var result = requestService.importRequests(csv);

        assertEquals(1, result.imported());
        var captor = org.mockito.ArgumentCaptor.forClass(BookRequest.class);
        verify(requestRepository).save(captor.capture());
        assertEquals("Bhagavata, Part 1", captor.getValue().getBookTitle());
        assertEquals(RequestStatus.IN_PROGRESS, captor.getValue().getStatus());
    }

    @Test
    void importRequests_missingRequiredHeader_throwsBadRequest() {
        assertThrows(BadRequestException.class,
                () -> requestService.importRequests("name,title\nRam,Gitagovinda\n"));
    }

    @Test
    void importRequests_emptyCsv_throwsBadRequest() {
        assertThrows(BadRequestException.class, () -> requestService.importRequests(""));
    }

    @Test
    void importRequests_badDate_isRowError() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        String csv = "loginId,bookTitle,requestDate\nram,Gitagovinda,not-a-date\n";

        var result = requestService.importRequests(csv);

        assertEquals(0, result.imported());
        assertEquals(1, result.failed());
    }

    @Test
    void updateCompletedDate_onCompleted_setsDate() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.COMPLETED);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updateCompletedDate(
                1L, java.time.LocalDate.of(2026, 11, 20));

        assertEquals(java.time.LocalDate.of(2026, 11, 20),
                response.completedDate().toLocalDate());
    }

    @Test
    void updateCompletedDate_onNonCompleted_throwsBadRequest() {
        BookRequest request = sampleRequest(300); // status NEW
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class, () -> requestService.updateCompletedDate(
                1L, java.time.LocalDate.of(2026, 11, 20)));
    }

    @Test
    void updateCompletedDate_null_clearsDate() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.COMPLETED);
        request.setCompletedDate(LocalDateTime.now());
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updateCompletedDate(1L, null);

        assertNull(response.completedDate());
    }

    @Test
    void adminCreateRequest_explicitCompletedDate_winsOverRequestDate() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, 300, null, null,
                        java.time.LocalDate.of(2026, 10, 1), RequestStatus.COMPLETED,
                        java.time.LocalDate.of(2026, 11, 5), null, null, null, null, null));

        assertEquals(java.time.LocalDate.of(2026, 11, 5),
                response.completedDate().toLocalDate());
    }

    @Test
    void importRequests_completedDateColumn_isUsed() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        String csv = "loginId,bookTitle,requestDate,status,completedDate\n"
                + "ram,Gitagovinda,2026-10-01,COMPLETED,2026-11-05\n";

        var result = requestService.importRequests(csv);

        assertEquals(1, result.imported());
        var captor = org.mockito.ArgumentCaptor.forClass(BookRequest.class);
        verify(requestRepository).save(captor.capture());
        assertEquals(java.time.LocalDate.of(2026, 11, 5),
                captor.getValue().getCompletedDate().toLocalDate());
    }

    @Test
    void updateRequest_fullEdit_updatesAllFields() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda Vol 2", 350, 200, "https://example.com/v2",
                        "Updated notes", java.time.LocalDate.of(2026, 11, 1),
                        RequestStatus.IN_PROGRESS, null, null, null, null, null));

        assertEquals("Gitagovinda Vol 2", response.bookTitle());
        assertEquals(350, response.pagesRequested());
        assertEquals(200, response.pagesDelivered());
        assertEquals(java.time.LocalDate.of(2026, 11, 1),
                response.requestDate().toLocalDate());
        assertEquals("IN_PROGRESS", response.status());
        assertNull(response.completedDate());
    }

    @Test
    void updateRequest_toCompleted_setsCompletedDateAndAutoFillsPages() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null,
                        RequestStatus.COMPLETED, java.time.LocalDate.of(2026, 12, 1), null, null, null, null));

        assertEquals("COMPLETED", response.status());
        assertEquals(300, response.pagesDelivered());
        assertEquals(java.time.LocalDate.of(2026, 12, 1),
                response.completedDate().toLocalDate());
    }

    @Test
    void updateRequest_awayFromCompleted_clearsCompletedDate() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.COMPLETED);
        request.setCompletedDate(LocalDateTime.now());
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, 150, null, null, null,
                        RequestStatus.IN_PROGRESS, null, null, null, null, null));

        assertEquals("IN_PROGRESS", response.status());
        assertNull(response.completedDate());
    }

    @Test
    void updateRequest_unknownId_throwsNotFound() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> requestService.updateRequest(99L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null, null, null, null)));
    }

    @Test
    void updateStatus_toCompleted_sendsCompletionEmail() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.updateStatus(1L, RequestStatus.COMPLETED);

        verify(emailService).sendCompletionEmail(request);
    }

    @Test
    void updateStatus_alreadyCompleted_noSecondEmail() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.COMPLETED);
        request.setCompletedDate(LocalDateTime.now());
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.updateStatus(1L, RequestStatus.COMPLETED);

        verify(emailService, org.mockito.Mockito.never()).sendCompletionEmail(any());
    }

    @Test
    void updatePriority_setsFlag() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updatePriority(1L, true);

        assertEquals(true, response.priority());
    }

    @Test
    void bulkUpdate_setsStatusPagesAndPriority_skipsUnknownIds() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        BookRequest b = sampleRequest(200);
        ReflectionTestUtils.setField(b, "id", 2L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(b));
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        var updated = requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L, 2L, 99L), RequestStatus.OCR, 50, true, null, null));

        assertEquals(2, updated.size());
        assertEquals("OCR", updated.get(0).status());
        assertEquals(50, updated.get(0).pagesDelivered());
        assertEquals(true, updated.get(0).priority());
        assertEquals("OCR", updated.get(1).status());
    }

    @Test
    void bulkUpdate_toCompleted_autoFillsPagesAndEmails() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));

        var updated = requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L), RequestStatus.COMPLETED, null, null, null, null));

        assertEquals("COMPLETED", updated.get(0).status());
        assertEquals(300, updated.get(0).pagesDelivered());
        assertNotNull(updated.get(0).completedDate());
        verify(emailService).sendCompletionEmail(a);
    }

    @Test
    void deleteRequest_softDeletesIt() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.deleteRequest(1L);

        assertTrue(request.isDeleted());
        verify(requestRepository).save(request);
    }

    @Test
    void restoreRequest_undeletesIt() {
        BookRequest request = sampleRequest(300);
        request.setDeleted(true);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        var restored = requestService.restoreRequest(1L);

        assertFalse(request.isDeleted());
        assertEquals("Gitagovinda", restored.bookTitle());
    }

    @Test
    void deleteRequest_unknownId_throwsNotFound() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> requestService.deleteRequest(99L));
    }

    @Test
    void createRequest_duplicateTitle_throwsConflict() {
        BookRequest existing = sampleRequest(300);
        when(requestRepository.findByUserIdAndBookTitleIgnoreCase(7L, "Gitagovinda"))
                .thenReturn(List.of(existing));

        assertThrows(ConflictException.class, () -> requestService.createRequest(user,
                new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null)));
    }

    @Test
    void createRequest_duplicateTitleWithForce_ok() {
        BookRequest existing = sampleRequest(300);
        when(requestRepository.findByUserIdAndBookTitleIgnoreCase(7L, "Gitagovinda"))
                .thenReturn(List.of(existing));

        BookRequestResponse response = requestService.createRequest(user,
                new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, true));

        assertEquals("NEW", response.status());
    }

    @Test
    void history_returnsEventsForRequest() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        var event = new com.sarat.bookrequest.model.RequestEvent(
                1L, "Gitagovinda", "CREATED", "Request created by Ram Kumar");
        when(eventRepository.findByRequestIdOrderByCreatedAtDesc(1L))
                .thenReturn(List.of(event));

        var history = requestService.history(1L);

        assertEquals(1, history.size());
        assertEquals("CREATED", history.get(0).eventType());
    }

    @Test
    void summary_countsByStatus() {
        BookRequest a = sampleRequest(300);
        BookRequest b = sampleRequest(100);
        b.setStatus(RequestStatus.COMPLETED);
        b.setPagesDelivered(100);
        when(requestRepository.findAll()).thenReturn(List.of(a, b));
        when(requestRepository.countByStatus(RequestStatus.NEW)).thenReturn(1L);
        when(requestRepository.countByStatus(RequestStatus.IN_PROGRESS)).thenReturn(0L);
        when(requestRepository.countByStatus(RequestStatus.OCR)).thenReturn(0L);
        when(requestRepository.countByStatus(RequestStatus.COMPLETED)).thenReturn(1L);
        when(requestRepository.countByStatus(RequestStatus.REJECTED)).thenReturn(0L);

        var s = requestService.summary();

        assertEquals(2, s.totalRequests());
        assertEquals(1, s.notStarted());
        assertEquals(1, s.completed());
        assertEquals(400, s.totalPagesRequested());
        assertEquals(100, s.totalPagesDelivered());
    }

    @Test
    void summary_pagesDeliveredCountsCompletedOnly() {
        BookRequest ocr = sampleRequest(300);
        ocr.setStatus(RequestStatus.OCR);
        ocr.setPagesDelivered(250); // OCR progress must NOT count as delivered
        BookRequest done = sampleRequest(100);
        done.setStatus(RequestStatus.COMPLETED);
        done.setPagesDelivered(100);
        when(requestRepository.findAll()).thenReturn(List.of(ocr, done));

        var s = requestService.summary();

        assertEquals(100, s.totalPagesDelivered());
    }

    @Test
    void addNote_savesAndLogsEvent() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(noteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var note = requestService.addNote(1L, "Admin", "OCR started today");

        assertEquals("OCR started today", note.text());
        assertEquals("Admin", note.authorName());
        verify(eventRepository).save(any());
        verify(emailService).sendNoteEmail(request, "OCR started today");
    }

    @Test
    void myNotes_otherUsersRequest_throwsNotFound() {
        BookRequest request = sampleRequest(300);
        AppUser other = new AppUser("other", "Other", "o@example.com", "hash", Role.USER);
        ReflectionTestUtils.setField(other, "id", 99L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(NotFoundException.class, () -> requestService.myNotes(other, 1L));
    }

    @Test
    void addMyNote_ownRequest_savesAsUserAndEmailsAdmins() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        AppUser admin = new AppUser("admin", "Sarat Babu", "admin@example.com", "hash", Role.ADMIN);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(noteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of(admin));

        var note = requestService.addMyNote(user, 1L, "  Please check page 10  ");

        assertEquals("USER", note.author());
        assertEquals("Ram Kumar", note.authorName());
        assertEquals("Please check page 10", note.text());
        verify(eventRepository).save(any());
        verify(emailService).sendEmail(eq("admin@example.com"), any(), any());
    }

    @Test
    void addMyNote_otherUsersRequest_throwsNotFound() {
        BookRequest request = sampleRequest(300);
        AppUser other = new AppUser("other", "Other", "o@example.com", "hash", Role.USER);
        ReflectionTestUtils.setField(other, "id", 99L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(NotFoundException.class,
                () -> requestService.addMyNote(other, 1L, "Hello"));
    }

    @Test
    void progressPoints_parsesPageEventsWithStartAndEnd() {
        LocalDateTime t0 = LocalDateTime.of(2026, 12, 1, 9, 0);
        LocalDateTime t1 = LocalDateTime.of(2026, 12, 2, 9, 0);
        LocalDateTime t2 = LocalDateTime.of(2026, 12, 3, 9, 0);
        BookRequest request = sampleRequest(300);
        request.setRequestDate(t0);
        request.setPagesDelivered(120);

        RequestEvent e1 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Pages delivered: 0 → 40");
        ReflectionTestUtils.setField(e1, "createdAt", t1);
        RequestEvent e2 = new RequestEvent(1L, "Gitagovinda", "STATUS_CHANGED",
                "Status: New → In Progress");
        ReflectionTestUtils.setField(e2, "createdAt", t1.plusHours(1));
        RequestEvent e3 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Bulk update — Pages delivered: 40 → 90");
        ReflectionTestUtils.setField(e3, "createdAt", t2);
        RequestEvent e4 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Pages updated by admin");
        ReflectionTestUtils.setField(e4, "createdAt", t2.plusHours(1));

        // Repository returns newest first; the helper must sort ascending.
        List<ProgressPoint> points = BookRequestService.progressPoints(
                request, List.of(e4, e3, e2, e1));

        assertEquals(4, points.size());
        assertEquals(t0, points.get(0).date());
        assertEquals(0, points.get(0).pages());
        assertEquals(t1, points.get(1).date());
        assertEquals(40, points.get(1).pages());
        assertEquals(t2, points.get(2).date());
        assertEquals(90, points.get(2).pages());
        assertEquals(120, points.get(3).pages());
    }

    @Test
    void parseDeliveredPages_extractsNewTotalOrNull() {
        assertEquals(50, BookRequestService.parseDeliveredPages("Pages delivered: 10 → 50"));
        assertEquals(90, BookRequestService.parseDeliveredPages(
                "Bulk update — Pages delivered: 40 → 90"));
        assertNull(BookRequestService.parseDeliveredPages("Details edited"));
        assertNull(BookRequestService.parseDeliveredPages("Pages delivered: 10 → "));
        assertNull(BookRequestService.parseDeliveredPages(null));
    }

    @Test
    void dashboard_dueThisWeekAndUpdatedToday() {
        BookRequest a = sampleRequest(300);
        a.setDueDate(java.time.LocalDateTime.now().plusDays(3));
        ReflectionTestUtils.setField(a, "updatedAt", java.time.LocalDateTime.now());
        BookRequest b = sampleRequest(100);
        b.setDueDate(java.time.LocalDateTime.now().plusDays(30));
        ReflectionTestUtils.setField(b, "updatedAt",
                java.time.LocalDateTime.now().minusDays(2));
        when(requestRepository.findAll()).thenReturn(List.of(a, b));
        when(requestRepository.countByStatus(any())).thenReturn(0L);
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.countByEnabledTrue()).thenReturn(1L);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(a, b));

        var d = requestService.dashboard();

        assertEquals(1, d.dueThisWeek().size()); // only a is due within 7 days
        assertEquals(1, d.updatedToday().size()); // only a was touched today
    }

    @Test
    void myUpdates_returnsMeaningfulEventsForOwnRequests() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(request));
        var statusEvent = new com.sarat.bookrequest.model.RequestEvent(
                1L, "Gitagovinda", "STATUS_CHANGED", "Status: New → OCR");
        var createdEvent = new com.sarat.bookrequest.model.RequestEvent(
                1L, "Gitagovinda", "CREATED", "Request created by Ram Kumar");
        when(eventRepository.findByRequestIdInOrderByCreatedAtDesc(List.of(1L)))
                .thenReturn(List.of(statusEvent, createdEvent));

        var updates = requestService.myUpdates(user);

        assertEquals(1, updates.size()); // CREATED is filtered out
        assertEquals("Gitagovinda", updates.get(0).bookTitle());
    }

    @Test
    void dashboard_staleCountsOpenUntouched() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "updatedAt",
                java.time.LocalDateTime.now().minusDays(20));
        BookRequest b = sampleRequest(100);
        b.setStatus(RequestStatus.COMPLETED);
        ReflectionTestUtils.setField(b, "updatedAt",
                java.time.LocalDateTime.now().minusDays(30));
        when(requestRepository.findAll()).thenReturn(List.of(a, b));
        when(requestRepository.countByStatus(any())).thenReturn(0L);
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.countByEnabledTrue()).thenReturn(1L);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(a, b));

        var d = requestService.dashboard();

        assertEquals(1, d.staleCount()); // only the open one counts
        assertEquals(1, d.staleRequests().size());
    }

    @Test
    void eta_estimatedForInProgressWithPace() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.IN_PROGRESS);
        request.setPagesDelivered(150);
        request.setRequestDate(java.time.LocalDateTime.now().minusDays(10));

        var response = com.sarat.bookrequest.dto.AdminBookRequestResponse.from(request);

        assertNotNull(response.estimatedCompletionDate());
        assertTrue(response.estimatedCompletionDate()
                .isAfter(java.time.LocalDateTime.now()));
    }

    @Test
    void eta_nullForNewRequest() {
        BookRequest request = sampleRequest(300);

        var response = com.sarat.bookrequest.dto.AdminBookRequestResponse.from(request);

        assertNull(response.estimatedCompletionDate());
    }

    @Test
    void dashboard_categoryCounts() {
        BookRequest a = sampleRequest(300);
        a.setCategory("Upanishad");
        BookRequest b = sampleRequest(100);
        b.setCategory("Upanishad");
        b.setStatus(RequestStatus.COMPLETED);
        BookRequest c = sampleRequest(50);
        when(requestRepository.findAll()).thenReturn(List.of(a, b, c));
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.countByEnabledTrue()).thenReturn(1L);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of(a, b, c));

        var d = requestService.dashboard();

        assertEquals(2, d.categoryCounts().size());
        assertEquals("Upanishad", d.categoryCounts().get(0).category());
        assertEquals(2, d.categoryCounts().get(0).total());
        assertEquals(1, d.categoryCounts().get(0).completed());
        assertEquals("Other", d.categoryCounts().get(1).category());
    }

    @Test
    void bulkUpdate_setsDueDateAndCategory() {
        BookRequest a = sampleRequest(300);
        BookRequest b = sampleRequest(100);
        ReflectionTestUtils.setField(b, "id", 2L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(b));
        LocalDateTime due = LocalDateTime.of(2026, 12, 20, 0, 0);

        requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L, 2L), null, null, null, due, "Upanishad"));

        assertEquals(due, a.getDueDate());
        assertEquals("Upanishad", a.getCategory());
        assertEquals(due, b.getDueDate());
        assertEquals("Upanishad", b.getCategory());
    }

    @Test
    void bulkUpdate_blankCategoryClearsIt() {
        BookRequest a = sampleRequest(300);
        a.setCategory("Purana");
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));

        requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L), null, null, null, null, "  "));

        assertNull(a.getCategory());
    }

    @Test
    void bulkUpdate_addPages_addsToEachRequest() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        a.setPagesDelivered(10);
        BookRequest b = sampleRequest(200);
        ReflectionTestUtils.setField(b, "id", 2L);
        b.setPagesDelivered(20);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(b));

        var updated = requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L, 2L), null, null, null, null, null, 5));

        assertEquals(15, a.getPagesDelivered());
        assertEquals(25, b.getPagesDelivered());
        assertEquals(15, updated.get(0).pagesDelivered());
        // The PAGES_UPDATED event keeps the "old → new" shape the
        // progress sparkline parser relies on.
        ArgumentCaptor<RequestEvent> captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository, atLeastOnce()).save(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(e ->
                "PAGES_UPDATED".equals(e.getEventType())
                        && e.getDescription().endsWith("→ 15")));
        assertTrue(captor.getAllValues().stream().anyMatch(e ->
                "PAGES_UPDATED".equals(e.getEventType())
                        && e.getDescription().endsWith("→ 25")));
    }

    @Test
    void bulkUpdate_addPages_floorsAtZero() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        a.setPagesDelivered(3);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));

        requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L), null, null, null, null, null, -10));

        assertEquals(0, a.getPagesDelivered());
    }

    @Test
    void updateMyRequest_editsNewRequest() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        var updated = requestService.updateMyRequest(user, 1L,
                new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda — Revised", 350, null, "Updated note", null));

        assertEquals("Gitagovinda — Revised", updated.bookTitle());
        assertEquals(350, request.getPagesRequested());
        assertEquals("Updated note", request.getNotes());
    }

    @Test
    void updateMyRequest_nonNewRejected() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.IN_PROGRESS);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class, () -> requestService.updateMyRequest(
                user, 1L, new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null)));
    }

    @Test
    void updateMyRequest_notOwnNotFound() {
        AppUser other = new AppUser("other", "Other User", "other@example.com", "hash", Role.USER);
        ReflectionTestUtils.setField(other, "id", 99L);
        BookRequest request = new BookRequest(other, "Other User", "other@example.com",
                "Gitagovinda", 300, null, null);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(NotFoundException.class, () -> requestService.updateMyRequest(
                user, 1L, new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null)));
    }

    @Test
    void cancelMyRequest_softDeletesNewRequest() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.cancelMyRequest(user, 1L);

        assertTrue(request.isDeleted());
    }

    @Test
    void cancelMyRequest_nonNewRejected() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.OCR);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class,
                () -> requestService.cancelMyRequest(user, 1L));
        assertFalse(request.isDeleted());
    }

    @Test
    void dashboard_countsByStatusAndPages() {
        BookRequest a = sampleRequest(300);
        a.setPagesDelivered(120);
        BookRequest b = sampleRequest(100);
        b.setStatus(RequestStatus.COMPLETED);
        b.setPagesDelivered(100);
        b.setCompletedDate(b.getRequestDate().plusDays(10));
        when(requestRepository.findAll()).thenReturn(List.of(a, b));
        when(requestRepository.countByStatus(RequestStatus.NEW)).thenReturn(1L);
        when(requestRepository.countByStatus(RequestStatus.IN_PROGRESS)).thenReturn(0L);
        when(requestRepository.countByStatus(RequestStatus.OCR)).thenReturn(0L);
        when(requestRepository.countByStatus(RequestStatus.COMPLETED)).thenReturn(1L);
        when(requestRepository.countByStatus(RequestStatus.REJECTED)).thenReturn(0L);
        when(userRepository.count()).thenReturn(5L);
        when(userRepository.countByEnabledTrue()).thenReturn(4L);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(b, a));

        var d = requestService.dashboard();

        assertEquals(2, d.totalRequests());
        assertEquals(1, d.notStarted());
        assertEquals(0, d.ocr());
        assertEquals(1, d.completed());
        assertEquals(400, d.totalPagesRequested());
        assertEquals(100, d.totalPagesDelivered()); // only COMPLETED book b counts (a's 120 excluded)
        assertEquals(5, d.totalUsers());
        assertEquals(4, d.activeUsers());
        assertEquals(50, d.completionPercent());
        assertEquals(25, d.pagesPercent());
        assertEquals(1, d.users().size());
        assertEquals("ram", d.users().get(0).loginId());
        assertEquals(2, d.users().get(0).total());
        assertEquals(1, d.users().get(0).completed());
        assertEquals(2, d.recentRequests().size());
        assertEquals(6, d.monthly().size());
        assertEquals(2, d.monthly().get(5).count()); // both requested "now"
        assertEquals(6, d.monthlyPages().size());
        assertEquals(400, d.monthlyPages().get(5).pagesRequested());
        assertEquals(100, d.monthlyPages().get(5).pagesDelivered()); // completed only
        assertEquals(180, d.pendingPages()); // a: 300 requested - 120 delivered
        assertEquals(10.0, d.avgCompletionDays());
        assertEquals(1, d.oldestPending().size()); // only a is open
        assertEquals(0, d.overdueCount()); // no due dates set
        assertEquals(0, d.overdueRequests().size());
    }

    @Test
    void dashboard_overdueCountsOpenPastDue() {
        BookRequest a = sampleRequest(300);
        a.setDueDate(java.time.LocalDateTime.now().minusDays(2));
        BookRequest b = sampleRequest(100);
        b.setStatus(RequestStatus.COMPLETED);
        b.setDueDate(java.time.LocalDateTime.now().minusDays(5));
        when(requestRepository.findAll()).thenReturn(List.of(a, b));
        when(requestRepository.countByStatus(any())).thenReturn(0L);
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.countByEnabledTrue()).thenReturn(1L);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc()).thenReturn(List.of(a, b));

        var d = requestService.dashboard();

        assertEquals(1, d.overdueCount()); // only the open one counts
        assertEquals(1, d.overdueRequests().size());
    }

    @Test
    void createRequest_notifiesAdminOfNewRequest() {
        requestService.createRequest(user,
                new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null));

        verify(notificationService).notify(
                eq(NotificationService.NEW_REQUEST),
                eq("Ram Kumar requested \"Gitagovinda\""),
                any(), eq("Gitagovinda"), eq("Ram Kumar"));
    }

    @Test
    void adminCreateRequest_doesNotNotifyAdmin() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null, null, null, null, null));

        verify(notificationService, org.mockito.Mockito.never())
                .notify(any(), any(), any(), any(), any());
    }

    @Test
    void addMyNote_notifiesAdminOfReply() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(noteRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(List.of());

        requestService.addMyNote(user, 1L, "Please check page 10");

        verify(notificationService).notify(
                eq(NotificationService.NOTE_REPLY),
                eq("Ram Kumar replied on \"Gitagovinda\": \"Please check page 10\""),
                eq(1L), eq("Gitagovinda"), eq("Ram Kumar"));
    }

    @Test
    void updateMyRequest_notifiesAdminOfEdit() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.updateMyRequest(user, 1L,
                new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda — Revised", 350, null, null, null));

        verify(notificationService).notify(
                eq(NotificationService.REQUEST_EDITED),
                eq("Ram Kumar edited their request for \"Gitagovinda — Revised\""),
                eq(1L), eq("Gitagovinda — Revised"), eq("Ram Kumar"));
    }

    @Test
    void cancelMyRequest_notifiesAdminOfCancellation() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.cancelMyRequest(user, 1L);

        verify(notificationService).notify(
                eq(NotificationService.REQUEST_CANCELLED),
                eq("Ram Kumar cancelled their request for \"Gitagovinda\""),
                eq(1L), eq("Gitagovinda"), eq("Ram Kumar"));
    }

    private BookRequest queuedRequest(AppUser owner, long id, String title,
                                      LocalDateTime requestDate, boolean priority,
                                      RequestStatus status) {
        BookRequest r = new BookRequest(owner, owner.getDisplayName(), owner.getEmail(),
                title, 100, null, null);
        ReflectionTestUtils.setField(r, "id", id);
        r.setRequestDate(requestDate);
        r.setPriority(priority);
        r.setStatus(status);
        return r;
    }

    @Test
    void myRequests_queuePositions_priorityFirstThenOldest() {
        AppUser other = new AppUser("sita", "Sita Devi", "sita@example.com", "hash", Role.USER);
        ReflectionTestUtils.setField(other, "id", 8L);
        LocalDateTime jan = LocalDateTime.of(2026, 1, 10, 9, 0);
        BookRequest mineOld = queuedRequest(user, 1L, "Old Book", jan, false, RequestStatus.NEW);
        BookRequest otherPriority = queuedRequest(other, 2L, "Priority Book",
                jan.plusDays(20), true, RequestStatus.IN_PROGRESS);
        BookRequest mineNew = queuedRequest(user, 3L, "New Book",
                jan.plusDays(30), false, RequestStatus.OCR);
        // Repository hands them back unordered; the service sorts the queue.
        when(requestRepository.findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(mineNew, mineOld, otherPriority));
        when(requestRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(eq(user.getId())))
                .thenReturn(List.of(mineNew, mineOld));

        List<BookRequestResponse> result = requestService.myRequests(user);

        assertEquals(3, result.get(0).queuePosition()); // mineNew: newest, no priority
        assertEquals(2, result.get(1).queuePosition()); // mineOld: behind the priority book
    }

    @Test
    void myRequests_queuePosition_nullForCompleted() {
        BookRequest done = queuedRequest(user, 5L, "Done Book",
                LocalDateTime.of(2026, 1, 1, 9, 0), false, RequestStatus.COMPLETED);
        when(requestRepository.findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of());
        when(requestRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(eq(user.getId())))
                .thenReturn(List.of(done));

        List<BookRequestResponse> result = requestService.myRequests(user);

        assertNull(result.get(0).queuePosition());
    }

    @Test
    void allRequests_sameBook_groupsCaseAndSpaceInsensitiveExcludesCompleted() {
        AppUser other = new AppUser("sita", "Sita Devi", "sita@example.com", "hash", Role.USER);
        ReflectionTestUtils.setField(other, "id", 8L);
        LocalDateTime jan = LocalDateTime.of(2026, 1, 10, 9, 0);
        BookRequest a = queuedRequest(user, 1L, "Gitagovinda", jan, false, RequestStatus.NEW);
        BookRequest b = queuedRequest(other, 2L, "  gitagovinda ", jan.plusDays(1), false, RequestStatus.OCR);
        BookRequest c = queuedRequest(user, 3L, "Bhagavata  Purana", jan.plusDays(2), false, RequestStatus.NEW);
        BookRequest d = queuedRequest(other, 4L, "bhagavata purana", jan.plusDays(3), false, RequestStatus.IN_PROGRESS);
        BookRequest unique = queuedRequest(other, 6L, "Devi Bhagavatam", jan.plusDays(4), false, RequestStatus.NEW);
        BookRequest done = queuedRequest(user, 5L, "Gitagovinda", jan.minusDays(5), false, RequestStatus.COMPLETED);
        when(requestRepository.findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc())
                .thenReturn(List.of(a, b, c, d, unique, done));
        // The open-queue query only returns open requests (completed excluded).
        when(requestRepository.findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(a, b, c, d, unique));

        List<AdminBookRequestResponse> result = requestService.allRequests();

        assertEquals(1, result.get(0).sameBookCount());
        assertEquals(List.of("Sita Devi"), result.get(0).sameBookUsers());
        assertEquals(1, result.get(1).sameBookCount());
        assertEquals(List.of("Ram Kumar"), result.get(1).sameBookUsers());
        assertEquals(1, result.get(2).sameBookCount()); // double space collapses
        assertEquals(1, result.get(3).sameBookCount());
        assertEquals(0, result.get(4).sameBookCount()); // unique title
        assertTrue(result.get(4).sameBookUsers().isEmpty());
        assertEquals(0, result.get(5).sameBookCount()); // completed: excluded both sides
        assertTrue(result.get(5).sameBookUsers().isEmpty());
    }

    @Test
    void normalizeTitle_trimsLowersAndCollapsesWhitespace() {
        assertEquals("bhagavata purana", BookRequestService.normalizeTitle("  Bhagavata   Purana "));
        assertEquals("", BookRequestService.normalizeTitle(null));
        assertEquals("", BookRequestService.normalizeTitle("   "));
    }

    @Test
    void createRequest_withLanguage_setsLanguage() {
        BookRequestResponse response = requestService.createRequest(user,
                new CreateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, "Sanskrit"));

        assertEquals("Sanskrit", response.language());
    }

    @Test
    void adminCreateRequest_withLanguage_setsLanguage() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null,
                        null, null, null, null, "Telugu"));

        assertEquals("Telugu", response.language());
    }

    @Test
    void updateRequest_withLanguage_updatesAndBlankClears() {
        BookRequest request = sampleRequest(300);
        request.setLanguage("Hindi");
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse updated = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null,
                        null, null, null, "Sanskrit"));
        assertEquals("Sanskrit", updated.language());

        AdminBookRequestResponse cleared = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null,
                        null, null, null, "  "));
        assertNull(cleared.language());
    }

    @Test
    void adminCreateRequest_withGeneratedBookName_setsIt() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null,
                        null, null, null, null, null, "Gitagovinda-Telugu-OCR.pdf"));

        assertEquals("Gitagovinda-Telugu-OCR.pdf", response.generatedBookName());
    }

    @Test
    void updateRequest_withGeneratedBookName_updatesAndBlankClears() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse updated = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null,
                        null, null, null, null, "Gitagovinda-Final.pdf"));
        assertEquals("Gitagovinda-Final.pdf", updated.generatedBookName());

        AdminBookRequestResponse cleared = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, null, null, null, null, null, null, null,
                        null, null, null, null, "  "));
        assertNull(cleared.generatedBookName());
    }

    @Test
    void updateGeneratedBookName_setsTrimsAndClears() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse updated = requestService.updateGeneratedBookName(
                1L, "  Gitagovinda-OCR-v2.pdf  ");
        assertEquals("Gitagovinda-OCR-v2.pdf", updated.generatedBookName());
        verify(eventRepository).save(any());

        AdminBookRequestResponse cleared = requestService.updateGeneratedBookName(1L, null);
        assertNull(cleared.generatedBookName());
    }

    @Test
    void updateBookLink_setsTrimsAndClears() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse updated = requestService.updateBookLink(
                1L, "  https://res.cloudinary.com/demo/book.pdf  ");
        assertEquals("https://res.cloudinary.com/demo/book.pdf", updated.bookLink());
        verify(eventRepository).save(any());

        AdminBookRequestResponse cleared = requestService.updateBookLink(1L, "  ");
        assertNull(cleared.bookLink());
    }

    @Test
    void dashboard_languageCounts() {
        BookRequest a = sampleRequest(300);
        a.setLanguage("Sanskrit");
        BookRequest b = sampleRequest(100);
        b.setLanguage("Sanskrit");
        b.setStatus(RequestStatus.COMPLETED);
        BookRequest c = sampleRequest(50);
        when(requestRepository.findAll()).thenReturn(List.of(a, b, c));
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.countByEnabledTrue()).thenReturn(1L);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of(a, b, c));

        var d = requestService.dashboard();

        assertEquals(2, d.languageCounts().size());
        assertEquals("Sanskrit", d.languageCounts().get(0).language());
        assertEquals(2, d.languageCounts().get(0).total());
        assertEquals(1, d.languageCounts().get(0).completed());
        assertEquals("Other", d.languageCounts().get(1).language());
    }

    @Test
    void importRequests_withLanguageColumn_setsLanguage() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        String csv = "loginId,bookTitle,language\n"
                + "ram,Gitagovinda,Sanskrit\n";

        var result = requestService.importRequests(csv);

        assertEquals(1, result.imported());
        var captor = org.mockito.ArgumentCaptor.forClass(BookRequest.class);
        verify(requestRepository).save(captor.capture());
        assertEquals("Sanskrit", captor.getValue().getLanguage());
    }

    @Test
    void activityFeed_returnsNewestWithCurrentTitles() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        request.setBookTitle("Gitagovinda — Revised");
        var newer = new com.sarat.bookrequest.model.RequestEvent(
                1L, "Gitagovinda", "PAGES_UPDATED", "Pages delivered: 0 → 120");
        var older = new com.sarat.bookrequest.model.RequestEvent(
                1L, "Gitagovinda", "CREATED", "Request created by Ram Kumar");
        when(eventRepository.findAllByOrderByCreatedAtDesc(any(
                org.springframework.data.domain.Pageable.class)))
                .thenReturn(List.of(newer, older));
        when(requestRepository.findAllById(any())).thenReturn(List.of(request));

        var feed = requestService.activityFeed(100);

        assertEquals(2, feed.size());
        assertEquals("PAGES_UPDATED", feed.get(0).type());
        assertEquals("Gitagovinda — Revised", feed.get(0).bookTitle());
        assertEquals(1L, feed.get(0).requestId());
        assertEquals("CREATED", feed.get(1).type());
        assertEquals("Gitagovinda — Revised", feed.get(1).bookTitle());
    }

    @Test
    void activityFeed_unknownRequest_fallsBackToStoredTitle() {
        var event = new com.sarat.bookrequest.model.RequestEvent(
                99L, "Old Title", "DELETED", "Request moved to recycle bin by admin");
        when(eventRepository.findAllByOrderByCreatedAtDesc(any(
                org.springframework.data.domain.Pageable.class)))
                .thenReturn(List.of(event));
        when(requestRepository.findAllById(any())).thenReturn(List.of());

        var feed = requestService.activityFeed(50);

        assertEquals(1, feed.size());
        assertEquals("Old Title", feed.get(0).bookTitle());
    }

    @Test
    void mergeRequests_setsMergedIntoIdOnSecondaries() {
        BookRequest primary = sampleRequest(300);
        ReflectionTestUtils.setField(primary, "id", 1L);
        BookRequest secondary = sampleRequest(300);
        ReflectionTestUtils.setField(secondary, "id", 2L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(primary));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(secondary));

        var result = requestService.mergeRequests(new MergeRequestsRequest(1L, List.of(2L)));

        assertEquals(1L, secondary.getMergedIntoId());
        assertEquals(2, result.size());
        assertEquals(1L, result.get(1).mergedIntoId());
        verify(eventRepository).save(any());
    }

    @Test
    void mergeRequests_mismatchedTitles_rejected() {
        BookRequest primary = sampleRequest(300);
        ReflectionTestUtils.setField(primary, "id", 1L);
        BookRequest other = new BookRequest(user, "Ram Kumar", "ram@example.com",
                "Skanda Puranam", 100, null, null);
        ReflectionTestUtils.setField(other, "id", 2L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(primary));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(other));

        assertThrows(BadRequestException.class,
                () -> requestService.mergeRequests(new MergeRequestsRequest(1L, List.of(2L))));
        assertNull(other.getMergedIntoId());
    }

    @Test
    void mergeRequests_completedPrimary_rejected() {
        BookRequest primary = sampleRequest(300);
        ReflectionTestUtils.setField(primary, "id", 1L);
        primary.setStatus(RequestStatus.COMPLETED);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(primary));

        assertThrows(BadRequestException.class,
                () -> requestService.mergeRequests(new MergeRequestsRequest(1L, List.of(2L))));
    }

    private BookRequest titledRequest(long id, String title, LocalDateTime requestDate) {
        BookRequest r = new BookRequest(user, "Ram Kumar", "ram@example.com",
                title, 100, null, null);
        ReflectionTestUtils.setField(r, "id", id);
        r.setRequestDate(requestDate);
        return r;
    }

    @Test
    void mergeSuggestions_groupsExactNormalizedTitles() {
        LocalDateTime base = LocalDateTime.of(2026, 11, 1, 10, 0);
        BookRequest a = titledRequest(1L, "Gitagovinda", base);
        BookRequest b = titledRequest(2L, "  gitagovinda ", base.plusDays(1));
        BookRequest c = titledRequest(3L, "GITAGOVINDA!", base.plusDays(2));
        BookRequest d = titledRequest(4L, "Skanda Puranam", base.plusDays(3));
        BookRequest e = titledRequest(5L, "skanda puranam", base.plusDays(4));
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(a, b, c, d, e));

        var groups = requestService.mergeSuggestions();

        assertEquals(2, groups.size());
        // Largest group first; members oldest first.
        assertEquals(3, groups.get(0).requests().size());
        assertEquals("Gitagovinda", groups.get(0).representativeTitle());
        assertEquals(1L, groups.get(0).requests().get(0).id());
        assertEquals(2L, groups.get(0).requests().get(1).id());
        assertEquals(3L, groups.get(0).requests().get(2).id());
        assertEquals("ram", groups.get(0).requests().get(0).requesterLoginId());
        assertEquals("NEW", groups.get(0).requests().get(0).status());
        assertEquals(2, groups.get(1).requests().size());
    }

    @Test
    void mergeSuggestions_groupsNearMissTitles() {
        LocalDateTime base = LocalDateTime.of(2026, 11, 1, 10, 0);
        // Levenshtein 1 (spacing difference).
        BookRequest a = titledRequest(1L, "Gitagovinda", base);
        BookRequest b = titledRequest(2L, "Gita Govinda", base.plusDays(1));
        // Containment (volume suffix).
        BookRequest c = titledRequest(3L, "Skanda Puranam", base.plusDays(2));
        BookRequest d = titledRequest(4L, "Skanda Puranam Vol 1", base.plusDays(3));
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(a, b, c, d));

        var groups = requestService.mergeSuggestions();

        assertEquals(2, groups.size());
        assertTrue(groups.stream().allMatch(g -> g.requests().size() == 2));
    }

    @Test
    void mergeSuggestions_dissimilarTitles_noGroups() {
        LocalDateTime base = LocalDateTime.of(2026, 11, 1, 10, 0);
        BookRequest a = titledRequest(1L, "Gitagovinda", base);
        BookRequest b = titledRequest(2L, "Skanda Puranam", base.plusDays(1));
        BookRequest c = titledRequest(3L, "Bhagavata Purana", base.plusDays(2));
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(a, b, c));

        assertTrue(requestService.mergeSuggestions().isEmpty());
    }

    @Test
    void mergeSuggestions_excludesMergedDeletedAndNonOpen() {
        LocalDateTime base = LocalDateTime.of(2026, 11, 1, 10, 0);
        BookRequest open1 = titledRequest(1L, "Gitagovinda", base);
        BookRequest merged = titledRequest(2L, "Gitagovinda", base.plusDays(1));
        merged.setMergedIntoId(1L);
        BookRequest completed = titledRequest(3L, "Gitagovinda", base.plusDays(2));
        completed.setStatus(RequestStatus.COMPLETED);
        BookRequest rejected = titledRequest(4L, "Gitagovinda", base.plusDays(3));
        rejected.setStatus(RequestStatus.REJECTED);
        BookRequest deleted = titledRequest(5L, "Gitagovinda", base.plusDays(4));
        deleted.setDeleted(true);
        BookRequest open2 = titledRequest(6L, "Gitagovinda", base.plusDays(5));
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(open1, merged, completed, rejected, deleted, open2));

        var groups = requestService.mergeSuggestions();

        assertEquals(1, groups.size());
        assertEquals(2, groups.get(0).requests().size());
        assertEquals(1L, groups.get(0).requests().get(0).id());
        assertEquals(6L, groups.get(0).requests().get(1).id());
    }

    @Test
    void updateStatus_completingPrimary_propagatesToMergedSecondaries() {
        BookRequest primary = sampleRequest(300);
        ReflectionTestUtils.setField(primary, "id", 1L);
        primary.setBookLink("https://example.com/final");
        primary.setGeneratedBookName("Gitagovinda-final");
        BookRequest secondary = sampleRequest(250);
        ReflectionTestUtils.setField(secondary, "id", 2L);
        secondary.setMergedIntoId(1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(primary));
        when(requestRepository.findByMergedIntoId(1L)).thenReturn(List.of(secondary));

        requestService.updateStatus(1L, RequestStatus.COMPLETED);

        assertEquals(RequestStatus.COMPLETED, secondary.getStatus());
        assertEquals("https://example.com/final", secondary.getBookLink());
        assertEquals("Gitagovinda-final", secondary.getGeneratedBookName());
        assertEquals(250, secondary.getPagesDelivered());
        assertNotNull(secondary.getCompletedDate());
        verify(emailService).sendCompletionEmail(primary);
        verify(emailService).sendCompletionEmail(secondary);
    }

    @Test
    void dashboard_forecastFromRecentCompletions() {
        BookRequest done = sampleRequest(300);
        done.setStatus(RequestStatus.COMPLETED);
        done.setPagesDelivered(300);
        done.setCompletedDate(LocalDateTime.now().minusDays(5));
        BookRequest open = sampleRequest(600);
        open.setPagesDelivered(0);
        when(requestRepository.findAll()).thenReturn(List.of(done, open));
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of());

        var d = requestService.dashboard();

        assertNotNull(d.forecast());
        assertEquals(10.0, d.forecast().pagesPerDay(), 0.001); // 300 pages / 30 days
        assertEquals(600, d.forecast().pendingPages());
        assertEquals(LocalDate.now().plusDays(60), d.forecast().estimatedClearDate());
    }

    @Test
    void dashboard_forecastNullDateWhenNoRecentCompletions() {
        BookRequest open = sampleRequest(600);
        when(requestRepository.findAll()).thenReturn(List.of(open));
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of());

        var d = requestService.dashboard();

        assertNotNull(d.forecast());
        assertEquals(0.0, d.forecast().pagesPerDay(), 0.001);
        assertNull(d.forecast().estimatedClearDate());
    }

    @Test
    void assignRequest_toHelper_setsAssigneeAndLogsEvent() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        AppUser helper = new AppUser("kiran", "Kiran Helper",
                "kiran@example.com", "hash", Role.HELPER);
        ReflectionTestUtils.setField(helper, "id", 9L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(userRepository.findById(9L)).thenReturn(Optional.of(helper));

        var result = requestService.assignRequest(1L, 9L);

        assertEquals(9L, request.getAssigneeId());
        assertEquals(9L, result.assigneeId());
        assertEquals("Kiran Helper", result.assigneeName());
        ArgumentCaptor<RequestEvent> captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository).save(captor.capture());
        assertEquals("EDITED", captor.getValue().getEventType());
        assertEquals("Assigned to Kiran Helper", captor.getValue().getDescription());
    }

    @Test
    void assignRequest_toPlainUser_rejected() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        // `user` from setUp has role USER and id 7.
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class,
                () -> requestService.assignRequest(1L, 7L));
        assertNull(request.getAssigneeId());
    }

    @Test
    void assignRequest_unknownUser_rejected() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class,
                () -> requestService.assignRequest(1L, 404L));
        assertNull(request.getAssigneeId());
    }

    @Test
    void assignRequest_null_clearsAssignment() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        request.setAssigneeId(9L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        var result = requestService.assignRequest(1L, null);

        assertNull(request.getAssigneeId());
        assertNull(result.assigneeId());
        ArgumentCaptor<RequestEvent> captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository).save(captor.capture());
        assertEquals("Assignment cleared", captor.getValue().getDescription());
    }

    @Test
    void addBookFile_blankLabel_defaultsToFileAndLogsEvent() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(fileRepository.save(any(BookFile.class))).thenAnswer(invocation -> {
            BookFile file = invocation.getArgument(0);
            ReflectionTestUtils.setField(file, "id", 55L);
            return file;
        });

        BookFileResponse result = requestService.addBookFile(1L,
                new CreateBookFileRequest(" ", "https://example.com/part1.pdf"));

        assertEquals(55L, result.id());
        assertEquals("File", result.label());
        assertEquals("https://example.com/part1.pdf", result.url());
        ArgumentCaptor<RequestEvent> captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository).save(captor.capture());
        assertEquals("Book file added: File", captor.getValue().getDescription());
    }

    @Test
    void addBookFile_blankUrl_rejected() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class,
                () -> requestService.addBookFile(1L,
                        new CreateBookFileRequest("Part 1", "  ")));
    }

    @Test
    void deleteBookFile_wrongRequest_rejected() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        BookFile other = new BookFile(2L, "Part 1", "https://example.com/p1.pdf");
        ReflectionTestUtils.setField(other, "id", 55L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(fileRepository.findById(55L)).thenReturn(Optional.of(other));

        assertThrows(NotFoundException.class,
                () -> requestService.deleteBookFile(1L, 55L));
    }

    @Test
    void deleteBookFile_removesAndLogsEvent() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        BookFile file = new BookFile(1L, "Part 1", "https://example.com/p1.pdf");
        ReflectionTestUtils.setField(file, "id", 55L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(fileRepository.findById(55L)).thenReturn(Optional.of(file));

        requestService.deleteBookFile(1L, 55L);

        verify(fileRepository).delete(file);
        ArgumentCaptor<RequestEvent> captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository).save(captor.capture());
        assertEquals("Book file removed: Part 1", captor.getValue().getDescription());
    }

    @Test
    void searchNotes_returnsDistinctRequestIds() {
        RequestNote first = new RequestNote(3L, "ram", "Ram Kumar",
                "Scanning in progress");
        RequestNote second = new RequestNote(3L, "admin", "Admin",
                "OCR pending after scanning");
        RequestNote third = new RequestNote(5L, "ram", "Ram Kumar",
                "Scanning scheduled");
        when(noteRepository.findByTextContainingIgnoreCase("scanning"))
                .thenReturn(List.of(first, second, third));

        var ids = requestService.searchNotes("scanning");

        assertEquals(List.of(3L, 5L), ids);
    }

    @Test
    void searchNotes_blankQuery_returnsEmpty() {
        assertEquals(List.of(), requestService.searchNotes("  "));
        assertEquals(List.of(), requestService.searchNotes(null));
    }

    // ---- v39: daily target, plan my day, batch complete ----

    @Test
    void dailyTarget_unset_returnsNull() {
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_TARGET_KEY))
                .thenReturn(Optional.empty());

        assertNull(requestService.getDailyTargetPages());
    }

    @Test
    void dailyTarget_setAndGet_roundTrips() {
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_TARGET_KEY))
                .thenReturn(Optional.empty(),
                        Optional.of(new AppSetting(
                                BookRequestService.DAILY_TARGET_KEY, "400")));

        Integer set = requestService.setDailyTargetPages(400);

        assertEquals(400, set);
        ArgumentCaptor<AppSetting> captor = ArgumentCaptor.forClass(AppSetting.class);
        verify(settingRepository).save(captor.capture());
        assertEquals(BookRequestService.DAILY_TARGET_KEY, captor.getValue().getSettingKey());
        assertEquals("400", captor.getValue().getSettingValue());
        assertEquals(400, requestService.getDailyTargetPages());
    }

    @Test
    void dailyTarget_zero_clears() {
        Integer result = requestService.setDailyTargetPages(0);

        assertNull(result);
        verify(settingRepository).deleteBySettingKey(BookRequestService.DAILY_TARGET_KEY);
    }

    @Test
    void dailyTarget_negative_rejected() {
        assertThrows(BadRequestException.class,
                () -> requestService.setDailyTargetPages(-5));
    }

    @Test
    void parsePagesDelta_extractsDeltaOrNull() {
        assertEquals(40, BookRequestService.parsePagesDelta("Pages delivered: 10 → 50"));
        assertEquals(90, BookRequestService.parsePagesDelta(
                "Bulk update — Pages delivered: 0 → 90"));
        assertEquals(-50, BookRequestService.parsePagesDelta("Pages delivered: 200 → 150"));
        assertNull(BookRequestService.parsePagesDelta("Details edited"));
        assertNull(BookRequestService.parsePagesDelta("Pages delivered: 10 → "));
        assertNull(BookRequestService.parsePagesDelta("Status: New → OCR"));
        assertNull(BookRequestService.parsePagesDelta(null));
    }

    @Test
    void pagesDeltaSum_sumsOnlyPagesUpdatedEvents() {
        var e1 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Pages delivered: 0 → 120");
        var e2 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Bulk update — Pages delivered: 120 → 200");
        var e3 = new RequestEvent(2L, "Skanda Puranam", "PAGES_UPDATED",
                "Pages delivered: 200 → 150"); // correction: −50
        var other = new RequestEvent(2L, "Skanda Puranam", "STATUS_CHANGED",
                "Pages delivered: 0 → 999"); // wrong type: ignored
        var junk = new RequestEvent(2L, "Skanda Puranam", "PAGES_UPDATED",
                "Pages delivered updated"); // unparseable: counts 0

        int sum = BookRequestService.pagesDeltaSum(List.of(e1, e2, e3, other, junk));

        assertEquals(150, sum); // 120 + 80 − 50
        assertEquals(0, BookRequestService.pagesDeltaSum(List.of()));
        assertEquals(0, BookRequestService.pagesDeltaSum(null));
    }

    @Test
    void dashboard_pagesDeliveredToday_sumsTodayDeltas() {
        BookRequest open = sampleRequest(600);
        when(requestRepository.findAll()).thenReturn(List.of(open));
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of());
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_TARGET_KEY))
                .thenReturn(Optional.of(new AppSetting(
                        BookRequestService.DAILY_TARGET_KEY, "200")));
        var e1 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Pages delivered: 0 → 120");
        var e2 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Bulk update — Pages delivered: 120 → 200");
        var e3 = new RequestEvent(1L, "Gitagovinda", "PAGES_UPDATED",
                "Pages delivered: 200 → 150");
        when(eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        eq("PAGES_UPDATED"), any(), any()))
                .thenReturn(List.of(e1, e2, e3));

        var d = requestService.dashboard();

        assertEquals(200, d.dailyTargetPages());
        assertEquals(150, d.pagesDeliveredToday()); // 120 + 80 − 50

        // The queried window is the America/Chicago day: an event
        // stamped "now" (server-local) falls inside it, yesterday's
        // falls outside, whatever the server zone is.
        ArgumentCaptor<LocalDateTime> fromCaptor =
                ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> toCaptor =
                ArgumentCaptor.forClass(LocalDateTime.class);
        verify(eventRepository)
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        eq("PAGES_UPDATED"), fromCaptor.capture(), toCaptor.capture());
        LocalDateTime from = fromCaptor.getValue();
        LocalDateTime to = toCaptor.getValue();
        LocalDateTime now = LocalDateTime.now();
        assertEquals(from.plusDays(1), to);
        assertFalse(now.isBefore(from));
        assertTrue(now.isBefore(to));
        assertTrue(now.minusDays(1).isBefore(from));
    }

    private BookRequest planBook(long id, int requested, int delivered,
                                 LocalDateTime requestDate) {
        BookRequest r = sampleRequest(requested);
        ReflectionTestUtils.setField(r, "id", id);
        r.setPagesDelivered(delivered);
        r.setRequestDate(requestDate);
        ReflectionTestUtils.setField(r, "updatedAt", LocalDateTime.now());
        return r;
    }

    @Test
    void planToday_orderAndAccumulation() {
        LocalDateTime now = LocalDateTime.now();
        BookRequest priority = planBook(1L, 100, 0, now.minusDays(1));
        priority.setPriority(true);
        BookRequest overdue = planBook(2L, 50, 0, now.minusDays(10));
        overdue.setDueDate(now.minusDays(2));
        BookRequest dueSoon = planBook(3L, 80, 0, now.minusDays(5));
        dueSoon.setDueDate(now.plusDays(3));
        BookRequest stale = planBook(4L, 40, 0, now.minusDays(30));
        ReflectionTestUtils.setField(stale, "updatedAt", now.minusDays(20));
        BookRequest plainOlder = planBook(5L, 60, 0, now.minusDays(2));
        BookRequest plainNewer = planBook(6L, 500, 0, now.minusDays(1));
        BookRequest merged = planBook(7L, 999, 0, now.minusDays(3));
        merged.setPriority(true);
        merged.setMergedIntoId(1L); // merged secondaries never enter the plan
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(plainNewer, stale, merged, dueSoon, overdue,
                        plainOlder, priority));

        var plan = requestService.planToday(200);

        // priority(100) → overdue(50) → due soon(80) = 230 ≥ 200, stop.
        assertEquals(200, plan.targetPages());
        assertEquals(230, plan.plannedPages());
        assertEquals(List.of(1L, 2L, 3L),
                plan.requests().stream().map(AdminBookRequestResponse::id).toList());
    }

    @Test
    void planToday_defaultsToDailyTarget() {
        LocalDateTime now = LocalDateTime.now();
        BookRequest a = planBook(1L, 100, 0, now.minusDays(2));
        BookRequest b = planBook(2L, 100, 0, now.minusDays(1));
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_TARGET_KEY))
                .thenReturn(Optional.of(new AppSetting(
                        BookRequestService.DAILY_TARGET_KEY, "120")));
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(a, b));

        var plan = requestService.planToday(null);

        assertEquals(120, plan.targetPages());
        assertEquals(200, plan.plannedPages()); // both books: 100 < 120, +100 crosses
        assertEquals(2, plan.requests().size());
    }

    @Test
    void planToday_defaultsToForecastPace() {
        LocalDateTime now = LocalDateTime.now();
        BookRequest done = sampleRequest(300);
        done.setStatus(RequestStatus.COMPLETED);
        done.setPagesDelivered(300);
        done.setCompletedDate(now.minusDays(5));
        BookRequest open = planBook(1L, 50, 0, now.minusDays(1));
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_TARGET_KEY))
                .thenReturn(Optional.empty());
        when(requestRepository.findAll()).thenReturn(List.of(done, open));
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(open));

        var plan = requestService.planToday(null);

        assertEquals(10, plan.targetPages()); // 300 pages / 30 days, rounded
        assertEquals(50, plan.plannedPages());
        assertEquals(1, plan.requests().size());
    }

    @Test
    void planToday_fallback500() {
        LocalDateTime now = LocalDateTime.now();
        BookRequest open = planBook(1L, 50, 0, now.minusDays(1));
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_TARGET_KEY))
                .thenReturn(Optional.empty());
        when(requestRepository.findAll()).thenReturn(List.of(open));
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(open));

        var plan = requestService.planToday(null);

        assertEquals(500, plan.targetPages());
        assertEquals(50, plan.plannedPages());
    }

    @Test
    void batchComplete_completesWithLinkAndName() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        a.setStatus(RequestStatus.IN_PROGRESS);
        BookRequest b = sampleRequest(200);
        ReflectionTestUtils.setField(b, "id", 2L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(b));

        var result = requestService.batchComplete(new BatchCompleteRequest(
                List.of(1L, 2L), "https://example.com/final.pdf", "Final-Book"));

        assertEquals(2, result.size());
        for (BookRequest r : List.of(a, b)) {
            assertEquals(RequestStatus.COMPLETED, r.getStatus());
            assertNotNull(r.getCompletedDate());
            assertEquals("https://example.com/final.pdf", r.getBookLink());
            assertEquals("Final-Book", r.getGeneratedBookName());
        }
        assertEquals(300, a.getPagesDelivered()); // auto-filled on completion
        assertEquals(200, b.getPagesDelivered());
        assertEquals("COMPLETED", result.get(0).status());
        assertEquals("https://example.com/final.pdf", result.get(0).bookLink());
        verify(emailService).sendCompletionEmail(a);
        verify(emailService).sendCompletionEmail(b);
    }

    @Test
    void batchComplete_skipsAlreadyCompleted() {
        BookRequest done = sampleRequest(300);
        ReflectionTestUtils.setField(done, "id", 1L);
        done.setStatus(RequestStatus.COMPLETED);
        done.setBookLink("https://example.com/old.pdf");
        done.setPagesDelivered(280);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(done));

        var result = requestService.batchComplete(new BatchCompleteRequest(
                List.of(1L), "https://example.com/new.pdf", "New-Name"));

        assertEquals(1, result.size());
        assertEquals("https://example.com/old.pdf", done.getBookLink()); // untouched
        assertNull(done.getGeneratedBookName());
        assertEquals(280, done.getPagesDelivered());
        verify(emailService, never()).sendCompletionEmail(done);
    }

    @Test
    void batchComplete_emptyIds_rejected() {
        assertThrows(BadRequestException.class,
                () -> requestService.batchComplete(
                        new BatchCompleteRequest(List.of(), null, null)));
        assertThrows(BadRequestException.class,
                () -> requestService.batchComplete(
                        new BatchCompleteRequest(null, null, null)));
    }

    @Test
    void batchComplete_unknownIdSkipped() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        var result = requestService.batchComplete(new BatchCompleteRequest(
                List.of(99L), "https://example.com/final.pdf", null));

        assertEquals(List.of(), result);
    }

    // ---- v40: dashboard date range, activity heatmap, KPI trends ----

    private BookRequest datedRequest(long id, Integer pagesRequested,
                                     LocalDateTime requestDate) {
        BookRequest r = sampleRequest(pagesRequested);
        ReflectionTestUtils.setField(r, "id", id);
        r.setRequestDate(requestDate);
        ReflectionTestUtils.setField(r, "updatedAt", LocalDateTime.now());
        return r;
    }

    /** Server-local timestamp that is noon America/Chicago on the
     *  given date — round-trips to that Chicago date in any JVM zone. */
    private static LocalDateTime chicagoNoon(LocalDate date) {
        return date.atTime(12, 0).atZone(ZoneId.of("America/Chicago"))
                .withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    private static RequestEvent pagesEvent(long requestId, String description,
                                           LocalDateTime createdAt) {
        RequestEvent e = new RequestEvent(requestId, "Gitagovinda",
                "PAGES_UPDATED", description);
        if (createdAt != null) {
            ReflectionTestUtils.setField(e, "createdAt", createdAt);
        }
        return e;
    }

    @Test
    void dashboard_rangeScopesPeriodAggregates() {
        BookRequest a = datedRequest(1L, 300, LocalDateTime.of(2026, 11, 10, 10, 0));
        BookRequest b = datedRequest(2L, 100, LocalDateTime.of(2026, 11, 20, 10, 0));
        b.setStatus(RequestStatus.COMPLETED);
        b.setPagesDelivered(100);
        b.setCompletedDate(LocalDateTime.of(2026, 11, 25, 10, 0));
        BookRequest c = datedRequest(3L, 500, LocalDateTime.of(2026, 9, 1, 10, 0));
        c.setStatus(RequestStatus.COMPLETED);
        c.setPagesDelivered(500);
        c.setCompletedDate(LocalDateTime.of(2026, 9, 10, 10, 0));
        BookRequest d = datedRequest(4L, 50, LocalDateTime.of(2026, 12, 20, 10, 0));
        d.setDueDate(LocalDateTime.now().minusDays(1)); // overdue (current-state)
        when(requestRepository.findAll()).thenReturn(List.of(a, b, c, d));
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));

        var ranged = requestService.dashboard(
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        // Period aggregates cover only A and B (requested in November).
        assertEquals(2, ranged.totalRequests());
        assertEquals(1, ranged.notStarted());
        assertEquals(1, ranged.completed());
        assertEquals(400, ranged.totalPagesRequested());
        assertEquals(100, ranged.totalPagesDelivered()); // completed-only
        assertEquals(50, ranged.completionPercent());
        assertEquals(25, ranged.pagesPercent());
        assertEquals(2, ranged.users().get(0).total());
        assertEquals(1, ranged.users().get(0).completed());
        assertEquals(1, ranged.monthly().size());
        assertEquals("2026-11", ranged.monthly().get(0).month());
        assertEquals(2, ranged.monthly().get(0).count());
        assertEquals(400, ranged.monthlyPages().get(0).pagesRequested());
        assertEquals(100, ranged.monthlyPages().get(0).pagesDelivered());
        assertEquals(2, ranged.recentRequests().size());
        assertEquals(5.0, ranged.avgCompletionDays());
        assertEquals(LocalDate.of(2026, 11, 1), ranged.rangeFrom());
        assertEquals(LocalDate.of(2026, 11, 30), ranged.rangeTo());
        // Current-state figures ignore the range: D is overdue and
        // its 50 pages still count as pending.
        assertEquals(1, ranged.overdueCount());
        assertEquals(350, ranged.pendingPages()); // A 300 + D 50

        // Without a range everything is back to all-time.
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of());
        var allTime = requestService.dashboard();
        assertEquals(4, allTime.totalRequests());
        assertEquals(6, allTime.monthly().size());
        assertNull(allTime.rangeFrom());
        assertNull(allTime.rangeTo());
    }

    @Test
    void activityHeatmap_zeroFillsAndSumsDeltas() {
        LocalDate today = LocalDate.now(ZoneId.of("America/Chicago"));
        var e1 = pagesEvent(1L, "Pages delivered: 0 → 40", chicagoNoon(today));
        var e2 = pagesEvent(1L, "Pages delivered: 40 → 25", chicagoNoon(today));
        var e3 = pagesEvent(2L, "Pages delivered: 0 → 10",
                chicagoNoon(today.minusDays(2)));
        var wrongType = new RequestEvent(2L, "Gitagovinda", "STATUS_CHANGED",
                "Pages delivered: 0 → 999");
        ReflectionTestUtils.setField(wrongType, "createdAt", chicagoNoon(today));
        var junk = pagesEvent(2L, "Pages delivered updated", chicagoNoon(today));
        var noDate = pagesEvent(2L, "Pages delivered: 0 → 500", null);
        when(eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
                        eq("PAGES_UPDATED"), any(), any()))
                .thenReturn(List.of(e1, e2, e3, wrongType, junk, noDate));

        var days = requestService.activityHeatmap(30);

        assertEquals(30, days.size());
        assertEquals(today.minusDays(29).toString(), days.get(0).date());
        assertEquals(0, days.get(0).pages()); // zero-filled
        assertEquals(today.minusDays(2).toString(), days.get(27).date());
        assertEquals(10, days.get(27).pages());
        assertEquals(today.toString(), days.get(29).date());
        assertEquals(25, days.get(29).pages()); // 40 − 15
    }

    @Test
    void activityHeatmap_clampsDays() {
        when(eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
                        eq("PAGES_UPDATED"), any(), any()))
                .thenReturn(List.of());

        assertEquals(30, requestService.activityHeatmap(5).size());
        assertEquals(366, requestService.activityHeatmap(1000).size());
        assertEquals(182, requestService.activityHeatmap(null).size());
    }

    @Test
    void buildTrends_bucketsByWeek() {
        LocalDate firstMonday = LocalDate.of(2026, 10, 19); // a Monday
        BookRequest r1 = datedRequest(1L, 100, chicagoNoon(firstMonday));
        BookRequest r2 = datedRequest(2L, 100, chicagoNoon(firstMonday.plusDays(8)));
        BookRequest r3 = datedRequest(3L, 100, chicagoNoon(firstMonday.minusDays(1)));
        BookRequest r4 = datedRequest(4L, 100, chicagoNoon(firstMonday.plusDays(2)));
        r4.setStatus(RequestStatus.COMPLETED);
        r4.setCompletedDate(chicagoNoon(firstMonday.plusDays(15)));
        BookRequest r5 = datedRequest(5L, 100, chicagoNoon(firstMonday.plusDays(3)));
        r5.setStatus(RequestStatus.COMPLETED);
        r5.setCompletedDate(chicagoNoon(firstMonday.plusDays(60))); // outside window

        var e1 = pagesEvent(1L, "Pages delivered: 0 → 30",
                chicagoNoon(firstMonday.plusDays(1)));
        var e2 = pagesEvent(1L, "Pages delivered: 30 → 10",
                chicagoNoon(firstMonday.plusDays(8)));
        var e3 = pagesEvent(1L, "Pages delivered: 0 → 999", null);
        var e4 = new RequestEvent(1L, "Gitagovinda", "STATUS_CHANGED",
                "Pages delivered: 0 → 999");
        ReflectionTestUtils.setField(e4, "createdAt",
                chicagoNoon(firstMonday.plusDays(1)));

        var trends = BookRequestService.buildTrends(
                List.of(r1, r2, r3, r4, r5), List.of(e1, e2, e3, e4), firstMonday);

        assertEquals(8, trends.weekLabels().size());
        assertEquals("2026-10-19", trends.weekLabels().get(0));
        assertEquals("2026-12-07", trends.weekLabels().get(7));
        assertEquals(List.of(3L, 1L, 0L, 0L, 0L, 0L, 0L, 0L), trends.newRequests());
        assertEquals(List.of(0L, 0L, 1L, 0L, 0L, 0L, 0L, 0L), trends.completed());
        assertEquals(List.of(30L, -20L, 0L, 0L, 0L, 0L, 0L, 0L),
                trends.pagesDelivered());
    }

    @Test
    void dashboard_trendsPresentWithEightWeeks() {
        when(requestRepository.findAll()).thenReturn(List.of(sampleRequest(100)));
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of());

        var d = requestService.dashboard();

        assertNotNull(d.trends());
        assertEquals(8, d.trends().weekLabels().size());
        assertEquals(8, d.trends().newRequests().size());
        assertEquals(8, d.trends().completed().size());
        assertEquals(8, d.trends().pagesDelivered().size());
        String thisMonday = LocalDate.now(ZoneId.of("America/Chicago"))
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
        assertEquals(thisMonday, d.trends().weekLabels().get(7));
    }

    // ---- v43: TRANSLATION / PDF_GENERATION statuses + phase pages ----

    @Test
    void updateStatus_toTranslation_setsStatusAndClearsCompletedDate() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.OCR);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.TRANSLATION);

        assertEquals("TRANSLATION", response.status());
        assertNull(response.completedDate());
    }

    @Test
    void updateStatus_toPdfGeneration_setsStatusAndClearsCompletedDate() {
        BookRequest request = sampleRequest(300);
        request.setStatus(RequestStatus.TRANSLATION);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.PDF_GENERATION);

        assertEquals("PDF_GENERATION", response.status());
        assertNull(response.completedDate());
    }

    @Test
    void updateStatus_toCompleted_autoFillsOcrAndTranslatedWhenZero() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.COMPLETED);

        assertEquals(300, response.pagesDelivered());
        assertEquals(300, response.pagesOcr());
        assertEquals(300, response.pagesTranslated());
    }

    @Test
    void updateStatus_toCompleted_keepsExplicitOcrAndTranslated() {
        BookRequest request = sampleRequest(300);
        request.setPagesOcr(280);
        request.setPagesTranslated(260);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response =
                requestService.updateStatus(1L, RequestStatus.COMPLETED);

        assertEquals(300, response.pagesDelivered());
        assertEquals(280, response.pagesOcr());
        assertEquals(260, response.pagesTranslated());
    }

    @Test
    void updatePagesOcr_withinBounds_ok() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updatePagesOcr(1L, 120);

        assertEquals(120, response.pagesOcr());
    }

    @Test
    void updatePagesOcr_negative_throwsBadRequest() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class,
                () -> requestService.updatePagesOcr(1L, -1));
    }

    @Test
    void updatePagesOcr_logsOcrUpdatedEvent() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.updatePagesOcr(1L, 120);

        var captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository).save(captor.capture());
        assertEquals("OCR_UPDATED", captor.getValue().getEventType());
        assertEquals("Pages OCR'd: 0 → 120", captor.getValue().getDescription());
    }

    @Test
    void updatePagesTranslated_withinBounds_ok() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updatePagesTranslated(1L, 90);

        assertEquals(90, response.pagesTranslated());
    }

    @Test
    void updatePagesTranslated_negative_throwsBadRequest() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        assertThrows(BadRequestException.class,
                () -> requestService.updatePagesTranslated(1L, -1));
    }

    @Test
    void updatePagesTranslated_logsTranslationUpdatedEvent() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        requestService.updatePagesTranslated(1L, 90);

        var captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository).save(captor.capture());
        assertEquals("TRANSLATION_UPDATED", captor.getValue().getEventType());
        assertEquals("Pages translated: 0 → 90", captor.getValue().getDescription());
    }

    @Test
    void updateRequest_setsPhasePages() {
        BookRequest request = sampleRequest(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));

        AdminBookRequestResponse response = requestService.updateRequest(1L,
                new UpdateBookRequestRequest("Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, 0, null, null, null,
                        RequestStatus.TRANSLATION, null, null, null, null, null, null,
                        null, null, 200, 120));

        assertEquals("TRANSLATION", response.status());
        assertEquals(200, response.pagesOcr());
        assertEquals(120, response.pagesTranslated());
    }

    @Test
    void bulkUpdate_absolutePhasePages_setsValues() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));

        var updated = requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L), null, null, null, null, null, null, 150, null, 80, null));

        assertEquals(150, updated.get(0).pagesOcr());
        assertEquals(80, updated.get(0).pagesTranslated());
    }

    @Test
    void bulkUpdate_addOcrAndTranslatedPages_flooredAtZero() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        a.setPagesOcr(10);
        a.setPagesTranslated(5);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));

        var updated = requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L), null, null, null, null, null, null, null, -50, null, -50));

        assertEquals(0, updated.get(0).pagesOcr());
        assertEquals(0, updated.get(0).pagesTranslated());
    }

    @Test
    void bulkUpdate_toCompleted_autoFillsPhasePages() {
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));

        var updated = requestService.bulkUpdate(new BulkUpdateRequest(
                List.of(1L), RequestStatus.COMPLETED, null, null, null, null));

        assertEquals("COMPLETED", updated.get(0).status());
        assertEquals(300, updated.get(0).pagesDelivered());
        assertEquals(300, updated.get(0).pagesOcr());
        assertEquals(300, updated.get(0).pagesTranslated());
    }

    @Test
    void dashboard_phaseTotalsAndStatusCounts() {
        BookRequest a = sampleRequest(300);
        a.setStatus(RequestStatus.TRANSLATION);
        a.setPagesOcr(300);
        a.setPagesTranslated(120);
        BookRequest b = sampleRequest(100);
        b.setStatus(RequestStatus.PDF_GENERATION);
        b.setPagesOcr(100);
        b.setPagesTranslated(100);
        BookRequest c = sampleRequest(50);
        c.setPagesOcr(10);
        when(requestRepository.findAll()).thenReturn(List.of(a, b, c));
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.countByEnabledTrue()).thenReturn(1L);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of(a, b, c));

        var d = requestService.dashboard();

        assertEquals(1, d.translation());
        assertEquals(1, d.pdfGeneration());
        assertEquals(410, d.totalPagesOcr());
        assertEquals(220, d.totalPagesTranslated());
        assertEquals(1, d.users().get(0).translation());
        assertEquals(1, d.users().get(0).pdfGeneration());
    }

    @Test
    void summary_countsTranslationAndPdfGeneration() {
        BookRequest a = sampleRequest(300);
        a.setStatus(RequestStatus.TRANSLATION);
        BookRequest b = sampleRequest(100);
        b.setStatus(RequestStatus.PDF_GENERATION);
        when(requestRepository.findAll()).thenReturn(List.of(a, b));

        var s = requestService.summary();

        assertEquals(1, s.translation());
        assertEquals(1, s.pdfGeneration());
    }

    @Test
    void updateStatus_completingPrimary_propagatesPhasePagesToMerged() {
        BookRequest primary = sampleRequest(300);
        ReflectionTestUtils.setField(primary, "id", 1L);
        BookRequest secondary = sampleRequest(250);
        ReflectionTestUtils.setField(secondary, "id", 2L);
        secondary.setMergedIntoId(1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(primary));
        when(requestRepository.findByMergedIntoId(1L)).thenReturn(List.of(secondary));

        requestService.updateStatus(1L, RequestStatus.COMPLETED);

        assertEquals(250, secondary.getPagesOcr());
        assertEquals(250, secondary.getPagesTranslated());
    }

    @Test
    void adminCreateRequest_withPhasePages_setsValues() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        AdminBookRequestResponse response = requestService.adminCreateRequest(
                new AdminCreateBookRequestRequest(7L, "Ram Kumar", "ram@example.com",
                        "Gitagovinda", 300, 0, null, null, null,
                        RequestStatus.TRANSLATION, null, null, null, null, null, null, null,
                        null, 300, 140));

        assertEquals("TRANSLATION", response.status());
        assertEquals(300, response.pagesOcr());
        assertEquals(140, response.pagesTranslated());
    }

    @Test
    void importRequests_withPhaseColumns_setsPhasePages() {
        when(userRepository.findByLoginId("ram")).thenReturn(Optional.of(user));
        String csv = "loginId,bookTitle,pagesRequested,pagesOcr,pagesTranslated,status\n"
                + "ram,Gitagovinda,300,300,120,TRANSLATION\n";

        var result = requestService.importRequests(csv);

        assertEquals(1, result.imported());
        var captor = ArgumentCaptor.forClass(BookRequest.class);
        verify(requestRepository).save(captor.capture());
        assertEquals(RequestStatus.TRANSLATION, captor.getValue().getStatus());
        assertEquals(300, captor.getValue().getPagesOcr());
        assertEquals(120, captor.getValue().getPagesTranslated());
    }

    // ---- v44: reassign book ownership between users ----

    private AppUser targetUser() {
        AppUser target = new AppUser("sita", "Sita Devi",
                "sita@example.com", "hash", Role.USER);
        ReflectionTestUtils.setField(target, "id", 8L);
        return target;
    }

    @Test
    void reassignRequest_toAnotherUser_movesOwnerAndLogsEvent() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        AppUser target = targetUser();
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(userRepository.findById(8L)).thenReturn(Optional.of(target));

        var result = requestService.reassignRequest(1L, 8L);

        assertEquals(target, request.getUser());
        assertEquals(8L, result.userId());
        assertEquals("Sita Devi", result.requesterDisplayName());
        assertEquals("sita", result.requesterLoginId());
        ArgumentCaptor<RequestEvent> captor = ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository).save(captor.capture());
        assertEquals("REASSIGNED", captor.getValue().getEventType());
        assertEquals("Reassigned from Ram Kumar to Sita Devi",
                captor.getValue().getDescription());
    }

    @Test
    void reassignRequest_targetMissing_rejected() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class,
                () -> requestService.reassignRequest(1L, 404L));
        assertEquals(user, request.getUser());
    }

    @Test
    void reassignRequest_sameOwner_rejected() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        // `user` from setUp owns the book and has id 7.
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class,
                () -> requestService.reassignRequest(1L, 7L));
        assertEquals(user, request.getUser());
    }

    @Test
    void reassignRequest_unknownBook_notFound() {
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> requestService.reassignRequest(99L, 8L));
    }

    @Test
    void reassignRequest_completedBook_allowed() {
        BookRequest request = sampleRequest(300);
        ReflectionTestUtils.setField(request, "id", 1L);
        request.setStatus(RequestStatus.COMPLETED);
        AppUser target = targetUser();
        when(requestRepository.findById(1L)).thenReturn(Optional.of(request));
        when(userRepository.findById(8L)).thenReturn(Optional.of(target));

        var result = requestService.reassignRequest(1L, 8L);

        assertEquals(target, request.getUser());
        assertEquals("COMPLETED", result.status());
    }

    @Test
    void bulkReassign_mixedOwners_movesAndSkips() {
        AppUser target = targetUser();
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        BookRequest b = new BookRequest(target, "Sita Devi", "sita@example.com",
                "Bhagavata", 200, null, null);
        ReflectionTestUtils.setField(b, "id", 2L);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(a));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(b));
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());
        when(userRepository.findById(8L)).thenReturn(Optional.of(target));

        var result = requestService.bulkReassign(
                new BulkReassignRequest(List.of(1L, 2L, 99L), 8L));

        assertEquals(1, result.moved());
        assertEquals(2, result.skipped());
        assertEquals(target, a.getUser());
        assertEquals(target, b.getUser()); // already the target's, untouched
        verify(eventRepository, times(1)).save(any(RequestEvent.class));
    }

    @Test
    void bulkReassign_targetMissing_rejected() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class,
                () -> requestService.bulkReassign(
                        new BulkReassignRequest(List.of(1L), 404L)));
    }

    @Test
    void bulkReassign_emptyIds_rejected() {
        assertThrows(BadRequestException.class,
                () -> requestService.bulkReassign(
                        new BulkReassignRequest(List.of(), 8L)));
        assertThrows(BadRequestException.class,
                () -> requestService.bulkReassign(
                        new BulkReassignRequest(null, 8L)));
    }

    @Test
    void reassignAll_movesOnlyThatUsersBooks() {
        AppUser target = targetUser();
        BookRequest a = sampleRequest(300);
        ReflectionTestUtils.setField(a, "id", 1L);
        BookRequest b = sampleRequest(200);
        ReflectionTestUtils.setField(b, "id", 2L);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(userRepository.findById(8L)).thenReturn(Optional.of(target));
        when(requestRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(7L))
                .thenReturn(List.of(a, b));

        var result = requestService.reassignAll(new ReassignAllRequest(7L, 8L));

        assertEquals(2, result.moved());
        assertEquals(0, result.skipped());
        assertEquals(target, a.getUser());
        assertEquals(target, b.getUser());
        verify(eventRepository, times(2)).save(any(RequestEvent.class));
    }

    @Test
    void reassignAll_sameUser_rejected() {
        assertThrows(BadRequestException.class,
                () -> requestService.reassignAll(new ReassignAllRequest(7L, 7L)));
    }

    @Test
    void reassignAll_unknownSource_rejected() {
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class,
                () -> requestService.reassignAll(new ReassignAllRequest(404L, 8L)));
    }

    @Test
    void reassignAll_unknownTarget_rejected() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(userRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class,
                () -> requestService.reassignAll(new ReassignAllRequest(7L, 404L)));
    }

    // ---- v45: phase bottleneck stats ----

    private static RequestEvent statusEvent(long requestId, String description,
                                            LocalDateTime createdAt) {
        RequestEvent e = new RequestEvent(requestId, "Gitagovinda",
                "STATUS_CHANGED", description);
        ReflectionTestUtils.setField(e, "createdAt", createdAt);
        return e;
    }

    @Test
    void parseStatusChange_parsesAllForms() {
        var plain = BookRequestService.parseStatusChange("Status: New → OCR");
        assertEquals(RequestStatus.NEW, plain[0]);
        assertEquals(RequestStatus.OCR, plain[1]);

        var bulk = BookRequestService.parseStatusChange(
                "Bulk update — Status: OCR → Translation");
        assertEquals(RequestStatus.OCR, bulk[0]);
        assertEquals(RequestStatus.TRANSLATION, bulk[1]);

        var merged = BookRequestService.parseStatusChange(
                "Status: Translation → Completed (merged into \"Gitagovinda\")");
        assertEquals(RequestStatus.TRANSLATION, merged[0]);
        assertEquals(RequestStatus.COMPLETED, merged[1]);

        var pdf = BookRequestService.parseStatusChange(
                "Status: In Progress → PDF Generation");
        assertEquals(RequestStatus.IN_PROGRESS, pdf[0]);
        assertEquals(RequestStatus.PDF_GENERATION, pdf[1]);

        assertNull(BookRequestService.parseStatusChange("Details edited"));
        assertNull(BookRequestService.parseStatusChange("Pages delivered: 10 → 50"));
        assertNull(BookRequestService.parseStatusChange(null));
    }

    @Test
    void buildPhaseStats_countsAveragesAndPagesRemaining() {
        LocalDateTime t0 = LocalDateTime.of(2026, 11, 1, 10, 0);
        LocalDateTime now = t0.plusDays(9);
        // Book A: NEW 2d → OCR 3d → TRANSLATION (still there, 4d).
        BookRequest a = sampleRequest(100);
        ReflectionTestUtils.setField(a, "id", 1L);
        ReflectionTestUtils.setField(a, "createdAt", t0);
        a.setStatus(RequestStatus.TRANSLATION);
        a.setPagesTranslated(40);
        // Book B: no history, still NEW since t0 → 9d in NEW.
        BookRequest b = sampleRequest(50);
        ReflectionTestUtils.setField(b, "id", 2L);
        ReflectionTestUtils.setField(b, "createdAt", t0);
        // Book C: NEW 1d → OCR (still there, 8d), 30/80 pages OCR'd.
        BookRequest c = sampleRequest(80);
        ReflectionTestUtils.setField(c, "id", 3L);
        ReflectionTestUtils.setField(c, "createdAt", t0);
        c.setStatus(RequestStatus.OCR);
        c.setPagesOcr(30);
        var events = List.of(
                statusEvent(1L, "Status: New → OCR", t0.plusDays(2)),
                statusEvent(1L, "Status: OCR → Translation", t0.plusDays(5)),
                statusEvent(3L, "Bulk update — Status: New → OCR", t0.plusDays(1)));

        var stats = BookRequestService.buildPhaseStats(List.of(a, b, c), events, now);

        assertEquals(6, stats.size());
        var byStatus = stats.stream().collect(java.util.stream.Collectors.toMap(
                PhaseStatResponse::status, s -> s));
        // NEW: A(2d) + B(9d) + C(1d) = 12/3 = 4.0; currently 1 (B).
        assertEquals(1, byStatus.get("NEW").currentCount());
        assertEquals(3, byStatus.get("NEW").booksMeasured());
        assertEquals(4.0, byStatus.get("NEW").avgDaysInPhase(), 0.001);
        // OCR: A(3d) + C(8d) = 11/2 = 5.5; currently 1 (C); 80−30 left.
        assertEquals(1, byStatus.get("OCR").currentCount());
        assertEquals(2, byStatus.get("OCR").booksMeasured());
        assertEquals(5.5, byStatus.get("OCR").avgDaysInPhase(), 0.001);
        assertEquals(50, byStatus.get("OCR").pagesRemaining());
        // TRANSLATION: A(4d); currently 1; 100−40 left.
        assertEquals(1, byStatus.get("TRANSLATION").currentCount());
        assertEquals(4.0, byStatus.get("TRANSLATION").avgDaysInPhase(), 0.001);
        assertEquals(60, byStatus.get("TRANSLATION").pagesRemaining());
        // Untouched phases: no books measured → null average.
        assertEquals(0, byStatus.get("PDF_GENERATION").currentCount());
        assertNull(byStatus.get("PDF_GENERATION").avgDaysInPhase());
        assertEquals(0, byStatus.get("COMPLETED").booksMeasured());
        assertNull(byStatus.get("COMPLETED").avgDaysInPhase());
    }

    @Test
    void phaseStats_serviceWiresRepositories() {
        LocalDateTime t0 = LocalDateTime.of(2026, 11, 1, 10, 0);
        BookRequest a = sampleRequest(100);
        ReflectionTestUtils.setField(a, "id", 1L);
        ReflectionTestUtils.setField(a, "createdAt", t0);
        when(requestRepository.findAll()).thenReturn(List.of(a));
        when(eventRepository.findByEventTypeOrderByCreatedAtAsc("STATUS_CHANGED"))
                .thenReturn(List.of());

        var stats = requestService.phaseStats();

        assertEquals(6, stats.size());
        assertEquals("NEW", stats.get(0).status()); // pipeline order
        assertEquals(1, stats.get(0).currentCount());
        assertEquals(1, stats.get(0).booksMeasured());
    }

    // ---- v45: reuse completed book ----

    private BookRequest completedBook(long id, String title, String link) {
        BookRequest r = sampleRequest(300);
        ReflectionTestUtils.setField(r, "id", id);
        r.setBookTitle(title);
        r.setStatus(RequestStatus.COMPLETED);
        r.setBookLink(link);
        r.setCompletedDate(LocalDateTime.of(2026, 11, 15, 10, 0));
        return r;
    }

    @Test
    void allRequests_openBookWithCompletedTwin_getsReuseCandidate() {
        BookRequest open = sampleRequest(300); // title "Gitagovinda"
        ReflectionTestUtils.setField(open, "id", 1L);
        BookRequest done = completedBook(2L, "Gita Govinda",
                "https://example.com/gg.pdf");
        when(requestRepository.findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc())
                .thenReturn(List.of(open));
        when(requestRepository.findByDeletedFalseAndStatusOrderByCompletedDateDesc(
                RequestStatus.COMPLETED)).thenReturn(List.of(done));

        var result = requestService.allRequests();

        assertEquals(1, result.size());
        var candidate = result.get(0).reuseCandidate();
        assertNotNull(candidate);
        assertEquals(2L, candidate.sourceId());
        assertEquals("Gita Govinda", candidate.title());
        assertEquals("Ram Kumar", candidate.ownerName());
        assertEquals("https://example.com/gg.pdf", candidate.bookLink());
        assertEquals(LocalDateTime.of(2026, 11, 15, 10, 0),
                candidate.completedDate());
    }

    @Test
    void allRequests_completedTwinWithoutLinkOrFiles_noCandidate() {
        BookRequest open = sampleRequest(300);
        ReflectionTestUtils.setField(open, "id", 1L);
        BookRequest done = completedBook(2L, "Gitagovinda", null);
        when(requestRepository.findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc())
                .thenReturn(List.of(open));
        when(requestRepository.findByDeletedFalseAndStatusOrderByCompletedDateDesc(
                RequestStatus.COMPLETED)).thenReturn(List.of(done));

        var result = requestService.allRequests();

        assertNull(result.get(0).reuseCandidate());
    }

    @Test
    void allRequests_completedTwinWithFilesOnly_getsCandidate() {
        BookRequest open = sampleRequest(300);
        ReflectionTestUtils.setField(open, "id", 1L);
        BookRequest done = completedBook(2L, "Gitagovinda", null);
        when(requestRepository.findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc())
                .thenReturn(List.of(open));
        when(requestRepository.findByDeletedFalseAndStatusOrderByCompletedDateDesc(
                RequestStatus.COMPLETED)).thenReturn(List.of(done));
        when(fileRepository.findByRequestIdInOrderByCreatedAtAsc(any()))
                .thenReturn(List.of(
                        new BookFile(2L, "Part 1", "https://example.com/p1.pdf")));

        var result = requestService.allRequests();

        assertNotNull(result.get(0).reuseCandidate());
        assertEquals(2L, result.get(0).reuseCandidate().sourceId());
    }

    @Test
    void reuseCompleted_copiesLinkNameFilesAndCompletes() {
        BookRequest target = sampleRequest(300);
        ReflectionTestUtils.setField(target, "id", 1L);
        BookRequest source = completedBook(2L, "Gitagovinda",
                "https://example.com/gg.pdf");
        source.setGeneratedBookName("Gitagovinda-Telugu.pdf");
        source.setPagesDelivered(300);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(target));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(source));
        when(fileRepository.findByRequestIdOrderByCreatedAtAsc(2L))
                .thenReturn(List.of(
                        new BookFile(2L, "Part 1", "https://example.com/p1.pdf")));

        var result = requestService.reuseCompleted(1L, 2L);

        assertEquals("COMPLETED", result.status());
        assertEquals("https://example.com/gg.pdf", target.getBookLink());
        assertEquals("Gitagovinda-Telugu.pdf", target.getGeneratedBookName());
        assertEquals(300, target.getPagesDelivered()); // auto-filled on completion
        ArgumentCaptor<BookFile> fileCaptor = ArgumentCaptor.forClass(BookFile.class);
        verify(fileRepository).save(fileCaptor.capture());
        assertEquals(1L, fileCaptor.getValue().getRequestId());
        assertEquals("Part 1", fileCaptor.getValue().getLabel());
        assertEquals("https://example.com/p1.pdf", fileCaptor.getValue().getUrl());
        verify(emailService).sendCompletionEmail(target);
        ArgumentCaptor<RequestEvent> eventCaptor =
                ArgumentCaptor.forClass(RequestEvent.class);
        verify(eventRepository, atLeastOnce()).save(eventCaptor.capture());
        assertTrue(eventCaptor.getAllValues().stream().anyMatch(e ->
                "REUSED_COMPLETED".equals(e.getEventType())
                        && "Reused completed book #2".equals(e.getDescription())));
    }

    @Test
    void reuseCompleted_titleMismatch_rejected() {
        BookRequest target = sampleRequest(300);
        ReflectionTestUtils.setField(target, "id", 1L);
        BookRequest source = completedBook(2L, "Skanda Puranam",
                "https://example.com/sp.pdf");
        when(requestRepository.findById(1L)).thenReturn(Optional.of(target));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(source));

        assertThrows(BadRequestException.class,
                () -> requestService.reuseCompleted(1L, 2L));
        assertEquals(RequestStatus.NEW, target.getStatus());
    }

    @Test
    void reuseCompleted_sourceNotCompleted_rejected() {
        BookRequest target = sampleRequest(300);
        ReflectionTestUtils.setField(target, "id", 1L);
        BookRequest source = sampleRequest(300);
        ReflectionTestUtils.setField(source, "id", 2L);
        source.setStatus(RequestStatus.OCR);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(target));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(source));

        assertThrows(BadRequestException.class,
                () -> requestService.reuseCompleted(1L, 2L));
    }

    @Test
    void reuseCompleted_targetAlreadyCompleted_rejected() {
        BookRequest target = completedBook(1L, "Gitagovinda",
                "https://example.com/a.pdf");
        BookRequest source = completedBook(2L, "Gitagovinda",
                "https://example.com/b.pdf");
        when(requestRepository.findById(1L)).thenReturn(Optional.of(target));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(source));

        assertThrows(BadRequestException.class,
                () -> requestService.reuseCompleted(1L, 2L));
    }

    // ---- v45: auto-advance at 100% ----

    @Test
    void advanceSuggestions_listsOnlyFullPhases() {
        BookRequest ocrFull = sampleRequest(100);
        ReflectionTestUtils.setField(ocrFull, "id", 1L);
        ocrFull.setStatus(RequestStatus.OCR);
        ocrFull.setPagesOcr(100);
        BookRequest ocrHalf = sampleRequest(100);
        ReflectionTestUtils.setField(ocrHalf, "id", 2L);
        ocrHalf.setStatus(RequestStatus.OCR);
        ocrHalf.setPagesOcr(50);
        BookRequest trFull = sampleRequest(80);
        ReflectionTestUtils.setField(trFull, "id", 3L);
        trFull.setStatus(RequestStatus.TRANSLATION);
        trFull.setPagesTranslated(90); // over 100%
        BookRequest noCount = sampleRequest(null);
        ReflectionTestUtils.setField(noCount, "id", 4L);
        noCount.setStatus(RequestStatus.OCR);
        noCount.setPagesOcr(10);
        when(requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(any()))
                .thenReturn(List.of(ocrFull, ocrHalf, trFull, noCount));

        var suggestions = requestService.advanceSuggestions();

        assertEquals(2, suggestions.size());
        assertEquals(1L, suggestions.get(0).id());
        assertEquals("OCR", suggestions.get(0).fromStatus());
        assertEquals("TRANSLATION", suggestions.get(0).toStatus());
        assertEquals(100, suggestions.get(0).percent());
        assertEquals(3L, suggestions.get(1).id());
        assertEquals("TRANSLATION", suggestions.get(1).fromStatus());
        assertEquals("PDF_GENERATION", suggestions.get(1).toStatus());
        assertEquals(113, suggestions.get(1).percent()); // 90/80 = 112.5 → 113
    }

    @Test
    void advanceRequests_advancesEligibleAndSkipsOthers() {
        BookRequest ocrFull = sampleRequest(100);
        ReflectionTestUtils.setField(ocrFull, "id", 1L);
        ocrFull.setStatus(RequestStatus.OCR);
        ocrFull.setPagesOcr(100);
        BookRequest ocrHalf = sampleRequest(100);
        ReflectionTestUtils.setField(ocrHalf, "id", 2L);
        ocrHalf.setStatus(RequestStatus.OCR);
        ocrHalf.setPagesOcr(50);
        when(requestRepository.findById(1L)).thenReturn(Optional.of(ocrFull));
        when(requestRepository.findById(2L)).thenReturn(Optional.of(ocrHalf));
        when(requestRepository.findById(99L)).thenReturn(Optional.empty());

        var result = requestService.advanceRequests(
                new AdvanceRequest(List.of(1L, 2L, 99L)));

        assertEquals(1, result.size());
        assertEquals("TRANSLATION", result.get(0).status());
        assertEquals(RequestStatus.TRANSLATION, ocrFull.getStatus());
        assertEquals(RequestStatus.OCR, ocrHalf.getStatus()); // untouched
        verify(emailService).sendStatusEmail(ocrFull, "OCR", "Translation");
    }

    @Test
    void advanceRequests_emptyIds_rejected() {
        assertThrows(BadRequestException.class,
                () -> requestService.advanceRequests(new AdvanceRequest(List.of())));
    }

    // ---- v45: per-phase daily targets, today sums, heatmap metric ----

    @Test
    void dashboard_phaseTodaySumsAndTargets() {
        BookRequest open = sampleRequest(600);
        when(requestRepository.findAll()).thenReturn(List.of(open));
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(user));
        when(requestRepository.findTop8ByDeletedFalseOrderByCreatedAtDesc())
                .thenReturn(List.of());
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_OCR_TARGET_KEY))
                .thenReturn(Optional.of(new AppSetting(
                        BookRequestService.DAILY_OCR_TARGET_KEY, "150")));
        when(settingRepository.findBySettingKey(
                BookRequestService.DAILY_TRANSLATION_TARGET_KEY))
                .thenReturn(Optional.of(new AppSetting(
                        BookRequestService.DAILY_TRANSLATION_TARGET_KEY, "90")));
        var o1 = new RequestEvent(1L, "Gitagovinda", "OCR_UPDATED",
                "Pages OCR'd: 0 → 70");
        var o2 = new RequestEvent(1L, "Gitagovinda", "OCR_UPDATED",
                "Bulk update — Pages OCR'd: 70 → 50"); // correction: −20
        var t1 = new RequestEvent(1L, "Gitagovinda", "TRANSLATION_UPDATED",
                "Pages translated: 0 → 45");
        when(eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        eq("OCR_UPDATED"), any(), any()))
                .thenReturn(List.of(o1, o2));
        when(eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        eq("TRANSLATION_UPDATED"), any(), any()))
                .thenReturn(List.of(t1));

        var d = requestService.dashboard();

        assertEquals(50, d.pagesOcrToday()); // 70 − 20
        assertEquals(45, d.pagesTranslatedToday());
        assertEquals(150, d.dailyOcrTarget());
        assertEquals(90, d.dailyTranslationTarget());
    }

    @Test
    void phaseTargets_setPartialAndClear() {
        when(settingRepository.findBySettingKey(BookRequestService.DAILY_OCR_TARGET_KEY))
                .thenReturn(Optional.empty(),
                        Optional.of(new AppSetting(
                                BookRequestService.DAILY_OCR_TARGET_KEY, "120")));
        when(settingRepository.findBySettingKey(
                BookRequestService.DAILY_TRANSLATION_TARGET_KEY))
                .thenReturn(Optional.empty());

        var result = requestService.setPhaseTargets(120, null);

        assertEquals(120, result.ocrPages());
        assertNull(result.translationPages()); // untouched
        ArgumentCaptor<AppSetting> captor = ArgumentCaptor.forClass(AppSetting.class);
        verify(settingRepository).save(captor.capture());
        assertEquals(BookRequestService.DAILY_OCR_TARGET_KEY,
                captor.getValue().getSettingKey());
        assertEquals("120", captor.getValue().getSettingValue());
        verify(settingRepository, never()).deleteBySettingKey(any());
    }

    @Test
    void phaseTargets_zeroClearsOne_negativeRejected() {
        var result = requestService.setPhaseTargets(0, null);

        assertNull(result.ocrPages());
        verify(settingRepository).deleteBySettingKey(
                BookRequestService.DAILY_OCR_TARGET_KEY);
        assertThrows(BadRequestException.class,
                () -> requestService.setPhaseTargets(-1, null));
        assertThrows(BadRequestException.class,
                () -> requestService.setPhaseTargets(null, -1));
    }

    @Test
    void activityHeatmap_metricOcr_sumsOcrDeltas() {
        LocalDate today = LocalDate.now(ZoneId.of("America/Chicago"));
        var e1 = new RequestEvent(1L, "Gitagovinda", "OCR_UPDATED",
                "Pages OCR'd: 0 → 30");
        ReflectionTestUtils.setField(e1, "createdAt", chicagoNoon(today));
        var e2 = new RequestEvent(1L, "Gitagovinda", "OCR_UPDATED",
                "Pages OCR'd: 30 → 10");
        ReflectionTestUtils.setField(e2, "createdAt", chicagoNoon(today));
        var wrongType = pagesEvent(1L, "Pages delivered: 0 → 999", chicagoNoon(today));
        when(eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
                        eq("OCR_UPDATED"), any(), any()))
                .thenReturn(List.of(e1, e2, wrongType));

        var days = requestService.activityHeatmap(30, "ocr");

        assertEquals(30, days.size());
        assertEquals(10, days.get(29).pages()); // 30 − 20; delivered event ignored
    }

    @Test
    void activityHeatmap_unknownMetric_rejected() {
        assertThrows(BadRequestException.class,
                () -> requestService.activityHeatmap(30, "banana"));
    }
}
