package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.AdminBookRequestResponse;
import com.sarat.bookrequest.dto.AdminCreateBookRequestRequest;
import com.sarat.bookrequest.dto.BookRequestResponse;
import com.sarat.bookrequest.dto.BulkUpdateRequest;
import com.sarat.bookrequest.dto.CreateBookRequestRequest;
import com.sarat.bookrequest.dto.DashboardResponse;
import com.sarat.bookrequest.dto.ImportResultResponse;
import com.sarat.bookrequest.dto.UpdateBookRequestRequest;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.BookRequest;
import com.sarat.bookrequest.model.RequestStatus;
import com.sarat.bookrequest.repository.AppUserRepository;
import com.sarat.bookrequest.repository.BookRequestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class BookRequestService {

    private final BookRequestRepository requestRepository;
    private final AppUserRepository userRepository;
    private final EmailService emailService;

    public BookRequestService(BookRequestRepository requestRepository,
                              AppUserRepository userRepository,
                              EmailService emailService) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    @Transactional
    public BookRequestResponse createRequest(AppUser user, CreateBookRequestRequest dto) {
        BookRequest request = new BookRequest(
                user,
                dto.personName(),
                dto.email(),
                dto.bookTitle(),
                dto.pagesRequested(),
                dto.bookLink(),
                dto.notes());
        return BookRequestResponse.from(requestRepository.save(request));
    }

    /** Only the caller's own requests, newest first. */
    @Transactional(readOnly = true)
    public List<BookRequestResponse> myRequests(AppUser user) {
        return requestRepository.findByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .map(BookRequestResponse::from)
                .toList();
    }

    /** Admin work queue: priority requests first, then oldest first. */
    @Transactional(readOnly = true)
    public List<AdminBookRequestResponse> allRequests() {
        return requestRepository.findAllByOrderByPriorityDescRequestDateAscCreatedAtAsc().stream()
                .map(AdminBookRequestResponse::from)
                .toList();
    }

    /**
     * Admin creates a request on behalf of a user (initial setup /
     * backfilling an existing list). Optional requestDate keeps the
     * original date; optional status/pagesDelivered carry over progress
     * already made. If created as COMPLETED, the completed date is the
     * given request date (or today when no date was given).
     */
    @Transactional
    public AdminBookRequestResponse adminCreateRequest(AdminCreateBookRequestRequest dto) {
        AppUser user = userRepository.findById(dto.userId())
                .orElseThrow(() -> new NotFoundException("User not found."));
        int delivered = dto.pagesDelivered() == null ? 0 : dto.pagesDelivered();
        // Delivered pages may be more or less than requested (actual book
        // size can differ from the estimate) — no upper-bound check.
        BookRequest request = new BookRequest(
                user,
                dto.personName(),
                dto.email(),
                dto.bookTitle(),
                dto.pagesRequested(),
                dto.bookLink(),
                dto.notes());
        if (dto.requestDate() != null) {
            request.setRequestDate(dto.requestDate().atStartOfDay());
        }
        request.setPagesDelivered(delivered);
        RequestStatus status = dto.status() == null ? RequestStatus.NEW : dto.status();
        request.setStatus(status);
        if (status == RequestStatus.COMPLETED) {
            if (delivered == 0 && dto.pagesRequested() != null) {
                request.setPagesDelivered(dto.pagesRequested());
            }
            request.setCompletedDate(dto.completedDate() != null
                    ? dto.completedDate().atStartOfDay()
                    : request.getRequestDate());
        }
        if (dto.priority() != null) {
            request.setPriority(dto.priority());
        }
        return AdminBookRequestResponse.from(requestRepository.save(request));
    }

    /**
     * Admin sets (or clears, with null) the completed date of a request.
     * Only a COMPLETED request can carry a completed date.
     */
    @Transactional
    public AdminBookRequestResponse updateCompletedDate(Long id, LocalDate completedDate) {
        BookRequest request = getRequest(id);
        if (request.getStatus() != RequestStatus.COMPLETED) {
            throw new BadRequestException(
                    "Only a completed request can have a completed date. Mark it Completed first.");
        }
        request.setCompletedDate(completedDate == null ? null : completedDate.atStartOfDay());
        return AdminBookRequestResponse.from(requestRepository.save(request));
    }

    /** Admin dashboard: progress counts, page totals, per-user summary,
     *  recent requests and a 6-month trend. */
    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        List<BookRequest> all = requestRepository.findAll();
        long pagesRequested = all.stream()
                .mapToLong(r -> r.getPagesRequested() == null ? 0 : r.getPagesRequested())
                .sum();
        long pagesDelivered = all.stream()
                .mapToLong(BookRequest::getPagesDelivered)
                .sum();
        long total = all.size();
        long completedCount = requestRepository.countByStatus(RequestStatus.COMPLETED);
        int completionPercent = total == 0 ? 0
                : (int) Math.round(completedCount * 100.0 / total);
        int pagesPercent = pagesRequested == 0 ? 0
                : (int) Math.round(pagesDelivered * 100.0 / pagesRequested);

        // Per-user summary (every user, even with zero requests).
        Map<Long, List<BookRequest>> byUser = all.stream()
                .collect(Collectors.groupingBy(r -> r.getUser().getId()));
        List<DashboardResponse.UserSummary> users = userRepository
                .findAllByOrderByCreatedAtAsc().stream()
                .map(u -> {
                    List<BookRequest> mine = byUser.getOrDefault(u.getId(), List.of());
                    return new DashboardResponse.UserSummary(
                            u.getLoginId(),
                            u.getDisplayName(),
                            mine.size(),
                            countStatus(mine, RequestStatus.NEW),
                            countStatus(mine, RequestStatus.IN_PROGRESS),
                            countStatus(mine, RequestStatus.OCR),
                            countStatus(mine, RequestStatus.COMPLETED),
                            countStatus(mine, RequestStatus.REJECTED),
                            mine.stream().mapToLong(
                                    r -> r.getPagesRequested() == null ? 0 : r.getPagesRequested()).sum(),
                            mine.stream().mapToLong(BookRequest::getPagesDelivered).sum());
                })
                .toList();

        // Last 6 calendar months (by request date), oldest first.
        List<DashboardResponse.MonthCount> monthly = new ArrayList<>();
        List<DashboardResponse.MonthPages> monthlyPages = new ArrayList<>();
        YearMonth current = YearMonth.now();
        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("yyyy-MM");
        for (int i = 5; i >= 0; i--) {
            YearMonth ym = current.minusMonths(i);
            List<BookRequest> inMonth = all.stream()
                    .filter(r -> YearMonth.from(r.getRequestDate()).equals(ym))
                    .toList();
            monthly.add(new DashboardResponse.MonthCount(ym.format(monthFmt), inMonth.size()));
            monthlyPages.add(new DashboardResponse.MonthPages(
                    ym.format(monthFmt),
                    inMonth.stream().mapToLong(
                            r -> r.getPagesRequested() == null ? 0 : r.getPagesRequested()).sum(),
                    inMonth.stream().mapToLong(BookRequest::getPagesDelivered).sum()));
        }

        // Average days from request to completion (completed with a date).
        Double avgCompletionDays = all.stream()
                .filter(r -> r.getStatus() == RequestStatus.COMPLETED
                        && r.getCompletedDate() != null)
                .mapToLong(r -> java.time.Duration.between(
                        r.getRequestDate(), r.getCompletedDate()).toDays())
                .average()
                .stream().boxed().findFirst().orElse(null);

        // Pages still to deliver on open (not completed/rejected) requests.
        long pendingPages = all.stream()
                .filter(r -> r.getStatus() == RequestStatus.NEW
                        || r.getStatus() == RequestStatus.IN_PROGRESS
                        || r.getStatus() == RequestStatus.OCR)
                .mapToLong(r -> Math.max(0,
                        (r.getPagesRequested() == null ? 0 : r.getPagesRequested())
                                - r.getPagesDelivered()))
                .sum();

        // Oldest open requests (waiting longest).
        List<AdminBookRequestResponse> oldestPending = all.stream()
                .filter(r -> r.getStatus() == RequestStatus.NEW
                        || r.getStatus() == RequestStatus.IN_PROGRESS
                        || r.getStatus() == RequestStatus.OCR)
                .sorted(java.util.Comparator.comparing(BookRequest::getRequestDate))
                .limit(5)
                .map(AdminBookRequestResponse::from)
                .toList();

        List<AdminBookRequestResponse> recent = requestRepository
                .findTop8ByOrderByCreatedAtDesc().stream()
                .map(AdminBookRequestResponse::from)
                .toList();

        return new DashboardResponse(
                total,
                requestRepository.countByStatus(RequestStatus.NEW),
                requestRepository.countByStatus(RequestStatus.IN_PROGRESS),
                requestRepository.countByStatus(RequestStatus.OCR),
                completedCount,
                requestRepository.countByStatus(RequestStatus.REJECTED),
                pagesRequested,
                pagesDelivered,
                userRepository.count(),
                userRepository.countByEnabledTrue(),
                completionPercent,
                pagesPercent,
                users,
                recent,
                monthly,
                monthlyPages,
                avgCompletionDays,
                pendingPages,
                oldestPending);
    }

    private long countStatus(List<BookRequest> requests, RequestStatus status) {
        return requests.stream().filter(r -> r.getStatus() == status).count();
    }

    /**
     * Admin edits an existing request (full update of editable fields:
     * person, email, title, pages, link, notes, request date, status,
     * completed date). Completed-date rules: only COMPLETED requests
     * carry one; when completing without an explicit date, keep the
     * existing date or use now. When completing without an explicit
     * pagesDelivered, delivered defaults to the requested pages.
     */
    @Transactional
    public AdminBookRequestResponse updateRequest(Long id, UpdateBookRequestRequest dto) {
        BookRequest request = getRequest(id);
        boolean wasCompleted = request.getStatus() == RequestStatus.COMPLETED;
        request.setPersonName(dto.personName());
        request.setEmail(dto.email());
        request.setBookTitle(dto.bookTitle());
        request.setPagesRequested(dto.pagesRequested());
        request.setBookLink(dto.bookLink());
        request.setNotes(dto.notes());
        if (dto.requestDate() != null) {
            request.setRequestDate(dto.requestDate().atStartOfDay());
        }
        RequestStatus status = dto.status() == null ? request.getStatus() : dto.status();
        request.setStatus(status);
        if (dto.pagesDelivered() != null) {
            request.setPagesDelivered(dto.pagesDelivered());
        } else if (status == RequestStatus.COMPLETED && dto.pagesRequested() != null) {
            request.setPagesDelivered(dto.pagesRequested());
        }
        if (status == RequestStatus.COMPLETED) {
            if (dto.completedDate() != null) {
                request.setCompletedDate(dto.completedDate().atStartOfDay());
            } else if (request.getCompletedDate() == null) {
                request.setCompletedDate(LocalDateTime.now());
            }
        } else {
            request.setCompletedDate(null);
        }
        if (dto.priority() != null) {
            request.setPriority(dto.priority());
        }
        BookRequest saved = requestRepository.save(request);
        if (!wasCompleted && status == RequestStatus.COMPLETED) {
            emailService.sendCompletionEmail(saved);
        }
        return AdminBookRequestResponse.from(saved);
    }

    @Transactional
    public AdminBookRequestResponse updateStatus(Long id, RequestStatus newStatus) {
        BookRequest request = getRequest(id);
        boolean wasCompleted = request.getStatus() == RequestStatus.COMPLETED;
        if (newStatus == RequestStatus.COMPLETED) {
            if (request.getStatus() != RequestStatus.COMPLETED) {
                request.setCompletedDate(LocalDateTime.now());
            }
            // A completed book counts as fully delivered unless the admin
            // adjusts the number afterwards.
            if (request.getPagesRequested() != null) {
                request.setPagesDelivered(request.getPagesRequested());
            }
        } else {
            request.setCompletedDate(null);
        }
        request.setStatus(newStatus);
        BookRequest saved = requestRepository.save(request);
        if (!wasCompleted && newStatus == RequestStatus.COMPLETED) {
            emailService.sendCompletionEmail(saved);
        }
        return AdminBookRequestResponse.from(saved);
    }

    @Transactional
    public AdminBookRequestResponse updatePriority(Long id, boolean priority) {
        BookRequest request = getRequest(id);
        request.setPriority(priority);
        return AdminBookRequestResponse.from(requestRepository.save(request));
    }

    /** Admin deletes a request (e.g. a duplicate entry). */
    @Transactional
    public void deleteRequest(Long id) {
        BookRequest request = getRequest(id);
        requestRepository.delete(request);
    }

    /**
     * Bulk update: applies the non-null fields (status, pagesDelivered,
     * priority) to every listed request. Unknown ids are skipped.
     * Completing a request sets its completed date and emails the user.
     */
    @Transactional
    public List<AdminBookRequestResponse> bulkUpdate(BulkUpdateRequest dto) {
        List<AdminBookRequestResponse> updated = new ArrayList<>();
        for (Long id : dto.ids()) {
            var found = requestRepository.findById(id);
            if (found.isEmpty()) {
                continue;
            }
            BookRequest request = found.get();
            boolean wasCompleted = request.getStatus() == RequestStatus.COMPLETED;
            if (dto.status() != null) {
                if (dto.status() == RequestStatus.COMPLETED) {
                    if (!wasCompleted) {
                        request.setCompletedDate(LocalDateTime.now());
                    }
                    if (dto.pagesDelivered() == null && request.getPagesRequested() != null) {
                        request.setPagesDelivered(request.getPagesRequested());
                    }
                } else {
                    request.setCompletedDate(null);
                }
                request.setStatus(dto.status());
            }
            if (dto.pagesDelivered() != null) {
                request.setPagesDelivered(dto.pagesDelivered());
            }
            if (dto.priority() != null) {
                request.setPriority(dto.priority());
            }
            BookRequest saved = requestRepository.save(request);
            if (!wasCompleted && saved.getStatus() == RequestStatus.COMPLETED) {
                emailService.sendCompletionEmail(saved);
            }
            updated.add(AdminBookRequestResponse.from(saved));
        }
        return updated;
    }

    @Transactional
    public AdminBookRequestResponse updatePagesDelivered(Long id, int pagesDelivered) {
        BookRequest request = getRequest(id);
        if (pagesDelivered < 0) {
            throw new BadRequestException("pagesDelivered cannot be negative.");
        }
        // No upper bound: delivered pages can exceed the requested estimate.
        request.setPagesDelivered(pagesDelivered);
        return AdminBookRequestResponse.from(requestRepository.save(request));
    }

    /**
     * Bulk-import book requests from CSV text (admin initial setup).
     * The first row must be a header naming the columns; loginId and
     * bookTitle are required, everything else is optional:
     *   loginId, personName, email, bookTitle, pagesRequested,
     *   pagesDelivered, bookLink, notes, requestDate, status
     * Blank personName/email fall back to the user's profile. Valid rows
     * are imported even if others fail; failures are reported per row
     * (row = line number in the file, header is line 1).
     */
    @Transactional
    public ImportResultResponse importRequests(String csv) {
        List<List<String>> rows = CsvParser.parse(csv);
        if (rows.isEmpty()) {
            throw new BadRequestException("CSV file is empty.");
        }
        Map<String, Integer> columns = mapHeader(rows.get(0));
        if (!columns.containsKey("loginid") || !columns.containsKey("booktitle")) {
            throw new BadRequestException(
                    "CSV header must include at least loginId and bookTitle columns.");
        }
        int imported = 0;
        List<ImportResultResponse.ImportRowError> errors = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            int line = r + 1; // header is line 1
            try {
                importRow(rows.get(r), columns);
                imported++;
            } catch (BadRequestException | NotFoundException e) {
                errors.add(new ImportResultResponse.ImportRowError(line, e.getMessage()));
            }
        }
        return new ImportResultResponse(imported, errors.size(), errors);
    }

    private void importRow(List<String> row, Map<String, Integer> columns) {
        String loginId = value(row, columns, "loginid");
        if (loginId == null || loginId.isBlank()) {
            throw new BadRequestException("loginId is required.");
        }
        AppUser user = userRepository.findByLoginId(loginId.trim())
                .orElseThrow(() -> new NotFoundException(
                        "User with loginId '" + loginId.trim() + "' not found."));
        String bookTitle = value(row, columns, "booktitle");
        if (bookTitle == null || bookTitle.isBlank()) {
            throw new BadRequestException("bookTitle is required.");
        }
        String personName = value(row, columns, "personname");
        if (personName == null || personName.isBlank()) {
            personName = user.getDisplayName();
        }
        String email = value(row, columns, "email");
        if (email == null || email.isBlank()) {
            email = user.getEmail();
        }
        if (email == null || !email.contains("@")) {
            throw new BadRequestException("email '" + email + "' is not valid.");
        }
        Integer pagesRequested = parseInt(value(row, columns, "pagesrequested"), "pagesRequested");
        if (pagesRequested != null && pagesRequested < 1) {
            throw new BadRequestException("pagesRequested must be at least 1.");
        }
        Integer pagesDelivered = parseInt(value(row, columns, "pagesdelivered"), "pagesDelivered");
        int delivered = pagesDelivered == null ? 0 : pagesDelivered;
        if (delivered < 0) {
            throw new BadRequestException("pagesDelivered cannot be negative.");
        }
        // No upper bound: delivered pages can exceed the requested estimate.
        LocalDate requestDate = parseDate(value(row, columns, "requestdate"));
        RequestStatus status = parseStatus(value(row, columns, "status"));

        BookRequest request = new BookRequest(
                user,
                personName.trim(),
                email.trim(),
                bookTitle.trim(),
                pagesRequested,
                blankToNull(value(row, columns, "booklink")),
                blankToNull(value(row, columns, "notes")));
        if (requestDate != null) {
            request.setRequestDate(requestDate.atStartOfDay());
        }
        request.setPagesDelivered(delivered);
        request.setStatus(status);
        if (status == RequestStatus.COMPLETED) {
            if (delivered == 0 && pagesRequested != null) {
                request.setPagesDelivered(pagesRequested);
            }
            LocalDate completedDate = parseDate(value(row, columns, "completeddate"));
            request.setCompletedDate(completedDate != null
                    ? completedDate.atStartOfDay()
                    : request.getRequestDate());
        }
        requestRepository.save(request);
    }

    private Map<String, Integer> mapHeader(List<String> header) {
        Map<String, String> aliases = Map.of(
                "name", "personname",
                "title", "booktitle",
                "book", "booktitle",
                "link", "booklink",
                "date", "requestdate");
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String key = header.get(i).trim().toLowerCase().replaceAll("[\\s_]+", "");
            columns.putIfAbsent(aliases.getOrDefault(key, key), i);
        }
        return columns;
    }

    private String value(List<String> row, Map<String, Integer> columns, String key) {
        Integer idx = columns.get(key);
        if (idx == null || idx >= row.size()) {
            return null;
        }
        return row.get(idx);
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private Integer parseInt(String s, String field) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            throw new BadRequestException(field + " '" + s.trim() + "' is not a number.");
        }
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String v = s.trim();
        List<DateTimeFormatter> formats = List.of(
                DateTimeFormatter.ISO_LOCAL_DATE,          // yyyy-MM-dd
                DateTimeFormatter.ofPattern("dd-MM-yyyy"),
                DateTimeFormatter.ofPattern("dd/MM/yyyy"),
                DateTimeFormatter.ofPattern("MM/dd/yyyy"));
        for (DateTimeFormatter f : formats) {
            try {
                return LocalDate.parse(v, f);
            } catch (DateTimeParseException ignored) {
                // try next format
            }
        }
        throw new BadRequestException(
                "requestDate '" + v + "' is not a recognized date (use yyyy-MM-dd).");
    }

    private RequestStatus parseStatus(String s) {
        if (s == null || s.isBlank()) {
            return RequestStatus.NEW;
        }
        String v = s.trim().toUpperCase().replaceAll("[\\s-]+", "_");
        try {
            return RequestStatus.valueOf(v);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("status '" + s.trim()
                    + "' is not valid (use NEW, IN_PROGRESS, OCR, REJECTED or COMPLETED).");
        }
    }

    private BookRequest getRequest(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Book request not found."));
    }
}
