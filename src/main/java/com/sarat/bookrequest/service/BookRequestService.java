package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.ActivityEventResponse;
import com.sarat.bookrequest.dto.AdminBookRequestResponse;
import com.sarat.bookrequest.dto.AdminCreateBookRequestRequest;
import com.sarat.bookrequest.dto.AdvanceRequest;
import com.sarat.bookrequest.dto.AdvanceSuggestionResponse;
import com.sarat.bookrequest.dto.BatchCompleteRequest;
import com.sarat.bookrequest.dto.BookFileResponse;
import com.sarat.bookrequest.dto.BookRequestResponse;
import com.sarat.bookrequest.dto.BulkReassignRequest;
import com.sarat.bookrequest.dto.BulkUpdateRequest;
import com.sarat.bookrequest.dto.CreateBookFileRequest;
import com.sarat.bookrequest.dto.CreateBookRequestRequest;
import com.sarat.bookrequest.dto.DashboardResponse;
import com.sarat.bookrequest.dto.HeatmapDayResponse;
import com.sarat.bookrequest.dto.ImportResultResponse;
import com.sarat.bookrequest.dto.MergeRequestsRequest;
import com.sarat.bookrequest.dto.MergeSuggestionResponse;
import com.sarat.bookrequest.dto.NoteResponse;
import com.sarat.bookrequest.dto.PhaseStatResponse;
import com.sarat.bookrequest.dto.PhaseTargetsResponse;
import com.sarat.bookrequest.dto.PlanTodayResponse;
import com.sarat.bookrequest.dto.ProgressPoint;
import com.sarat.bookrequest.dto.ReassignAllRequest;
import com.sarat.bookrequest.dto.ReassignResultResponse;
import com.sarat.bookrequest.dto.RequestEventResponse;
import com.sarat.bookrequest.dto.RequestSummaryResponse;
import com.sarat.bookrequest.dto.ReuseCandidateResponse;
import com.sarat.bookrequest.dto.StaffResponse;
import com.sarat.bookrequest.dto.UpdateBookRequestRequest;
import com.sarat.bookrequest.dto.UserUpdateResponse;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.ConflictException;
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
import com.sarat.bookrequest.repository.RequestEventRepository;
import com.sarat.bookrequest.repository.RequestNoteRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class BookRequestService {

    private final BookRequestRepository requestRepository;
    private final AppUserRepository userRepository;
    private final EmailService emailService;
    private final RequestEventRepository eventRepository;
    private final RequestNoteRepository noteRepository;
    private final NotificationService notificationService;
    private final BookFileRepository fileRepository;
    private final AppSettingRepository settingRepository;

    /** Setting key of the admin's daily page-delivery target. */
    static final String DAILY_TARGET_KEY = "dailyTargetPages";

    /** Setting keys of the per-phase daily page targets. */
    static final String DAILY_OCR_TARGET_KEY = "dailyOcrTargetPages";
    static final String DAILY_TRANSLATION_TARGET_KEY = "dailyTranslationTargetPages";

    /** "Today" for the daily target is the admin's local day. */
    private static final ZoneId ADMIN_ZONE = ZoneId.of("America/Chicago");

    public BookRequestService(BookRequestRepository requestRepository,
                              AppUserRepository userRepository,
                              EmailService emailService,
                              RequestEventRepository eventRepository,
                              RequestNoteRepository noteRepository,
                              NotificationService notificationService,
                              BookFileRepository fileRepository,
                              AppSettingRepository settingRepository) {
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.eventRepository = eventRepository;
        this.noteRepository = noteRepository;
        this.notificationService = notificationService;
        this.fileRepository = fileRepository;
        this.settingRepository = settingRepository;
    }

    private void logEvent(BookRequest request, String type, String description) {
        eventRepository.save(new RequestEvent(
                request.getId(), request.getBookTitle(), type, description));
    }

    private static String label(RequestStatus status) {
        return switch (status) {
            case NEW -> "New";
            case IN_PROGRESS -> "In Progress";
            case OCR -> "OCR";
            case TRANSLATION -> "Translation";
            case PDF_GENERATION -> "PDF Generation";
            case REJECTED -> "Rejected";
            case COMPLETED -> "Completed";
        };
    }

    // ---- Response enrichment: note counts + progress sparkline points
    // ---- + queue positions (user view) + same-book grouping (admin view)

    private static final List<RequestStatus> OPEN_STATUSES = List.of(
            RequestStatus.NEW, RequestStatus.IN_PROGRESS, RequestStatus.OCR,
            RequestStatus.TRANSLATION, RequestStatus.PDF_GENERATION);

    /** All open (not deleted, not completed/rejected) requests in queue
     *  order: priority first, then oldest request date, then lowest id.
     *  Merged secondaries are excluded — they complete with their
     *  primary instead of taking a queue slot of their own. The query
     *  already orders this way; the in-memory sort keeps the order
     *  explicit and testable. */
    private List<BookRequest> openQueue() {
        List<BookRequest> open = requestRepository
                .findByDeletedFalseAndStatusInOrderByPriorityDescRequestDateAscIdAsc(OPEN_STATUSES);
        if (open == null) {
            return List.of();
        }
        List<BookRequest> sorted = new ArrayList<>(open);
        sorted.removeIf(r -> r.getMergedIntoId() != null);
        sorted.sort(java.util.Comparator
                .comparingInt((BookRequest r) -> r.isPriority() ? 0 : 1)
                .thenComparing(BookRequest::getRequestDate,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder()))
                .thenComparing(BookRequest::getId,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
        return sorted;
    }

    /** 1-based queue position per open request id (absent = not in queue). */
    private Map<Long, Integer> queuePositions() {
        List<BookRequest> open = openQueue();
        Map<Long, Integer> positions = new HashMap<>();
        for (int i = 0; i < open.size(); i++) {
            positions.put(open.get(i).getId(), i + 1);
        }
        return positions;
    }

    /** Title normalization for same-book matching: trim, lowercase,
     *  collapse internal whitespace. */
    static String normalizeTitle(String title) {
        if (title == null) {
            return "";
        }
        return title.trim().toLowerCase().replaceAll("\\s+", " ");
    }

    /**
     * For each open request id, the person names of the OTHER open
     * requests with the same normalized title (empty when unique).
     */
    private Map<Long, List<String>> sameBookUsersByRequestId() {
        List<BookRequest> open = openQueue();
        Map<String, List<BookRequest>> byTitle = open.stream()
                .collect(Collectors.groupingBy(r -> normalizeTitle(r.getBookTitle())));
        Map<Long, List<String>> result = new HashMap<>();
        for (BookRequest r : open) {
            List<String> others = byTitle
                    .getOrDefault(normalizeTitle(r.getBookTitle()), List.of()).stream()
                    .filter(o -> !java.util.Objects.equals(o.getId(), r.getId()))
                    .map(BookRequest::getPersonName)
                    .toList();
            result.put(r.getId(), others);
        }
        return result;
    }

    /** Stronger title normalization for fuzzy duplicate matching:
     *  lowercase, strip punctuation/symbols, collapse whitespace.
     *  Letters, combining marks (e.g. Telugu vowel signs) and digits
     *  are kept so Indic-script titles survive normalization. */
    static String normalizeTitleFuzzy(String title) {
        if (title == null) {
            return "";
        }
        return title.toLowerCase()
                .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ")
                .trim()
                .replaceAll("\\s+", " ");
    }

    /** Classic Levenshtein edit distance (two-row dynamic program). */
    static int levenshtein(String a, String b) {
        if (a.equals(b)) {
            return 0;
        }
        if (a.isEmpty()) {
            return b.length();
        }
        if (b.isEmpty()) {
            return a.length();
        }
        int[] prev = new int[b.length() + 1];
        int[] curr = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(
                        Math.min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost);
            }
            int[] swap = prev;
            prev = curr;
            curr = swap;
        }
        return prev[b.length()];
    }

    /**
     * Fuzzy "same book" test used by merge suggestions and the merge
     * endpoint: normalized titles equal, one containing the other, or
     * within edit distance 2 (typos / spacing differences).
     */
    static boolean titlesSimilar(String a, String b) {
        String na = normalizeTitleFuzzy(a);
        String nb = normalizeTitleFuzzy(b);
        if (na.isEmpty() || nb.isEmpty()) {
            return false;
        }
        if (na.equals(nb) || na.contains(nb) || nb.contains(na)) {
            return true;
        }
        // Edit distance cannot beat the length difference; skip the DP
        // when the titles are obviously different books.
        if (Math.abs(na.length() - nb.length()) > 2) {
            return false;
        }
        return levenshtein(na, nb) <= 2;
    }

    /**
     * Suggested duplicate groups among open requests (not deleted, not
     * already merged, status New/In Progress/OCR/Translation/PDF
     * Generation), matched fuzzily by
     * title — broader than the exact same-book grouping. Each group
     * has at least two requests, oldest first; groups are sorted by
     * size descending.
     */
    @Transactional(readOnly = true)
    public List<MergeSuggestionResponse> mergeSuggestions() {
        List<BookRequest> open = new ArrayList<>();
        for (BookRequest r : openQueue()) {
            // openQueue() already excludes deleted/merged via its query
            // and in-memory filter; re-check defensively.
            if (!r.isDeleted() && OPEN_STATUSES.contains(r.getStatus())) {
                open.add(r);
            }
        }
        int n = open.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) {
            parent[i] = i;
        }
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (titlesSimilar(open.get(i).getBookTitle(), open.get(j).getBookTitle())) {
                    union(parent, i, j);
                }
            }
        }
        Map<Integer, List<BookRequest>> byRoot = new HashMap<>();
        for (int i = 0; i < n; i++) {
            byRoot.computeIfAbsent(find(parent, i), k -> new ArrayList<>()).add(open.get(i));
        }
        Comparator<BookRequest> oldestFirst = Comparator
                .comparing(BookRequest::getRequestDate,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(BookRequest::getId,
                        Comparator.nullsLast(Comparator.naturalOrder()));
        List<MergeSuggestionResponse> groups = new ArrayList<>();
        for (List<BookRequest> members : byRoot.values()) {
            if (members.size() < 2) {
                continue;
            }
            members.sort(oldestFirst);
            List<MergeSuggestionResponse.Item> items = members.stream()
                    .map(r -> new MergeSuggestionResponse.Item(
                            r.getId(),
                            r.getBookTitle(),
                            r.getUser() == null ? null : r.getUser().getLoginId(),
                            r.getStatus().name(),
                            r.getRequestDate()))
                    .toList();
            groups.add(new MergeSuggestionResponse(members.get(0).getBookTitle(), items));
        }
        groups.sort(Comparator
                .comparingInt((MergeSuggestionResponse g) -> g.requests().size()).reversed()
                .thenComparing(g -> g.requests().get(0).requestDate(),
                        Comparator.nullsLast(Comparator.naturalOrder())));
        return groups;
    }

    private static int find(int[] parent, int i) {
        int root = i;
        while (parent[root] != root) {
            root = parent[root];
        }
        while (parent[i] != root) {
            int next = parent[i];
            parent[i] = root;
            i = next;
        }
        return root;
    }

    private static void union(int[] parent, int i, int j) {
        int ri = find(parent, i);
        int rj = find(parent, j);
        if (ri != rj) {
            parent[rj] = ri;
        }
    }

    private BookRequestResponse toResponse(BookRequest request) {
        return BookRequestResponse.from(request,
                noteRepository.countByRequestId(request.getId()),
                progressPoints(request,
                        eventRepository.findByRequestIdOrderByCreatedAtDesc(request.getId())),
                queuePositions().get(request.getId()),
                assigneeName(request.getAssigneeId()),
                filesOf(request.getId()));
    }

    private AdminBookRequestResponse toAdminResponse(BookRequest request) {
        List<String> sameBook = sameBookUsersByRequestId()
                .getOrDefault(request.getId(), List.of());
        Map<Long, ReuseCandidateResponse> reuseCandidates =
                reuseCandidatesByRequestId(List.of(request));
        return AdminBookRequestResponse.from(request,
                noteRepository.countByRequestId(request.getId()),
                progressPoints(request,
                        eventRepository.findByRequestIdOrderByCreatedAtDesc(request.getId())),
                sameBook.size(),
                sameBook,
                assigneeName(request.getAssigneeId()),
                filesOf(request.getId()),
                request.getId() == null ? null : reuseCandidates.get(request.getId()));
    }

    private List<BookRequestResponse> toResponses(List<BookRequest> requests) {
        Map<Long, List<RequestEvent>> events = eventsByRequest(requests);
        Map<Long, Long> counts = noteCounts(requests);
        Map<Long, Integer> positions = queuePositions();
        Map<Long, String> assignees = assigneeNames(requests);
        Map<Long, List<BookFileResponse>> files = filesByRequest(requests);
        return requests.stream()
                .map(r -> BookRequestResponse.from(r,
                        counts.getOrDefault(r.getId(), 0L),
                        progressPoints(r, events.getOrDefault(r.getId(), List.of())),
                        positions.get(r.getId()),
                        r.getAssigneeId() == null ? null : assignees.get(r.getAssigneeId()),
                        files.getOrDefault(r.getId(), List.of())))
                .toList();
    }

    private List<AdminBookRequestResponse> toAdminResponses(List<BookRequest> requests) {
        Map<Long, List<RequestEvent>> events = eventsByRequest(requests);
        Map<Long, Long> counts = noteCounts(requests);
        Map<Long, List<String>> sameBook = sameBookUsersByRequestId();
        Map<Long, String> assignees = assigneeNames(requests);
        Map<Long, List<BookFileResponse>> files = filesByRequest(requests);
        Map<Long, ReuseCandidateResponse> reuseCandidates =
                reuseCandidatesByRequestId(requests);
        return requests.stream()
                .map(r -> {
                    List<String> others = sameBook.getOrDefault(r.getId(), List.of());
                    return AdminBookRequestResponse.from(r,
                            counts.getOrDefault(r.getId(), 0L),
                            progressPoints(r, events.getOrDefault(r.getId(), List.of())),
                            others.size(),
                            others,
                            r.getAssigneeId() == null ? null : assignees.get(r.getAssigneeId()),
                            files.getOrDefault(r.getId(), List.of()),
                            r.getId() == null ? null : reuseCandidates.get(r.getId()));
                })
                .toList();
    }

    /** Display name of the assignee, or null when unassigned/unknown. */
    private String assigneeName(Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        return userRepository.findById(assigneeId)
                .map(AppUser::getDisplayName)
                .orElse(null);
    }

    /** Assignee display names by user id, resolved in one batch query. */
    private Map<Long, String> assigneeNames(List<BookRequest> requests) {
        List<Long> ids = requests.stream()
                .map(BookRequest::getAssigneeId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<AppUser> users = userRepository.findAllById(ids);
        if (users == null) {
            return Map.of();
        }
        return users.stream().collect(Collectors.toMap(
                AppUser::getId, AppUser::getDisplayName, (a, b) -> a));
    }

    /** Files attached to one request, oldest first. */
    private List<BookFileResponse> filesOf(Long requestId) {
        List<BookFile> files = fileRepository.findByRequestIdOrderByCreatedAtAsc(requestId);
        if (files == null) {
            return List.of();
        }
        return files.stream().map(BookFileResponse::from).toList();
    }

    /** Files grouped by request id, resolved in one batch query. */
    private Map<Long, List<BookFileResponse>> filesByRequest(List<BookRequest> requests) {
        if (requests.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = requests.stream().map(BookRequest::getId).toList();
        List<BookFile> files = fileRepository.findByRequestIdInOrderByCreatedAtAsc(ids);
        if (files == null) {
            return Map.of();
        }
        return files.stream().collect(Collectors.groupingBy(
                BookFile::getRequestId,
                Collectors.mapping(BookFileResponse::from, Collectors.toList())));
    }

    /**
     * For each open (not deleted, not merged) request, the most
     * recently completed book with a similar title that has a book
     * link and/or attached files to reuse — resolved in batch (one
     * completed-books query + one files query), like sameBookCount.
     * Requests with no candidate are absent from the map.
     */
    private Map<Long, ReuseCandidateResponse> reuseCandidatesByRequestId(
            List<BookRequest> requests) {
        boolean anyEligible = requests.stream().anyMatch(r -> !r.isDeleted()
                && r.getMergedIntoId() == null
                && OPEN_STATUSES.contains(r.getStatus()));
        if (!anyEligible) {
            return Map.of();
        }
        List<BookRequest> completed = requestRepository
                .findByDeletedFalseAndStatusOrderByCompletedDateDesc(RequestStatus.COMPLETED);
        if (completed == null || completed.isEmpty()) {
            return Map.of();
        }
        // Only completed books with something to copy (a link or files)
        // can be reused.
        List<Long> completedIds = completed.stream().map(BookRequest::getId).toList();
        List<BookFile> completedFiles =
                fileRepository.findByRequestIdInOrderByCreatedAtAsc(completedIds);
        java.util.Set<Long> idsWithFiles = completedFiles == null ? java.util.Set.of()
                : completedFiles.stream().map(BookFile::getRequestId)
                        .collect(Collectors.toSet());
        List<BookRequest> sources = completed.stream()
                .filter(s -> (s.getBookLink() != null && !s.getBookLink().isBlank())
                        || idsWithFiles.contains(s.getId()))
                .toList();
        if (sources.isEmpty()) {
            return Map.of();
        }
        Map<Long, ReuseCandidateResponse> result = new HashMap<>();
        for (BookRequest r : requests) {
            if (r.isDeleted() || r.getMergedIntoId() != null
                    || !OPEN_STATUSES.contains(r.getStatus())) {
                continue;
            }
            for (BookRequest s : sources) {
                if (java.util.Objects.equals(s.getId(), r.getId())) {
                    continue;
                }
                if (titlesSimilar(r.getBookTitle(), s.getBookTitle())) {
                    result.put(r.getId(), new ReuseCandidateResponse(
                            s.getId(),
                            s.getBookTitle(),
                            s.getUser() == null ? null : s.getUser().getDisplayName(),
                            s.getCompletedDate(),
                            s.getBookLink()));
                    break;
                }
            }
        }
        return result;
    }

    private Map<Long, List<RequestEvent>> eventsByRequest(List<BookRequest> requests) {
        if (requests.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = requests.stream().map(BookRequest::getId).toList();
        return eventRepository.findByRequestIdInOrderByCreatedAtDesc(ids).stream()
                .collect(Collectors.groupingBy(RequestEvent::getRequestId));
    }

    private Map<Long, Long> noteCounts(List<BookRequest> requests) {
        if (requests.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = requests.stream().map(BookRequest::getId).toList();
        return noteRepository.findByRequestIdIn(ids).stream()
                .collect(Collectors.groupingBy(RequestNote::getRequestId, Collectors.counting()));
    }

    /**
     * Pages-delivered-over-time points for the card sparkline: a zero
     * point at the request date, one point per PAGES_UPDATED history
     * event (the new total is parsed from the "→ N" in the event
     * description), and a final point at now with the current total —
     * so the line always renders.
     */
    static List<ProgressPoint> progressPoints(BookRequest request, List<RequestEvent> events) {
        List<ProgressPoint> points = new ArrayList<>();
        LocalDateTime start = request.getRequestDate() != null
                ? request.getRequestDate() : request.getCreatedAt();
        if (start != null) {
            points.add(new ProgressPoint(start, 0));
        }
        if (events != null) {
            events.stream()
                    .filter(e -> "PAGES_UPDATED".equals(e.getEventType())
                            && e.getCreatedAt() != null)
                    .sorted(java.util.Comparator.comparing(RequestEvent::getCreatedAt))
                    .forEach(e -> {
                        Integer pages = parseDeliveredPages(e.getDescription());
                        if (pages != null) {
                            points.add(new ProgressPoint(e.getCreatedAt(), pages));
                        }
                    });
        }
        points.add(new ProgressPoint(LocalDateTime.now(), request.getPagesDelivered()));
        return points;
    }

    /** New pages total from a PAGES_UPDATED description ("... → 120"), or null. */
    static Integer parseDeliveredPages(String description) {
        if (description == null) {
            return null;
        }
        int arrow = description.lastIndexOf('→');
        if (arrow < 0) {
            return null;
        }
        String tail = description.substring(arrow + 1).trim();
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < tail.length(); i++) {
            char c = tail.charAt(i);
            if (!Character.isDigit(c)) {
                break;
            }
            digits.append(c);
        }
        if (digits.length() == 0) {
            return null;
        }
        try {
            return Integer.parseInt(digits.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Pages delta (new − old) from a PAGES_UPDATED description
     * ("Pages delivered: 10 → 120" or the bulk variant
     * "Bulk update — Pages delivered: 10 → 120"), or null when the
     * description does not parse. Negative deltas (corrections) count
     * as-is.
     */
    static Integer parsePagesDelta(String description) {
        if (description == null) {
            return null;
        }
        int arrow = description.lastIndexOf('→');
        if (arrow < 0) {
            return null;
        }
        Integer newPages = parseDeliveredPages(description);
        if (newPages == null) {
            return null;
        }
        // Old total: the run of digits immediately before the arrow.
        int end = arrow - 1;
        while (end >= 0 && Character.isWhitespace(description.charAt(end))) {
            end--;
        }
        int start = end;
        while (start >= 0 && Character.isDigit(description.charAt(start))) {
            start--;
        }
        if (start == end) {
            return null;
        }
        try {
            int oldPages = Integer.parseInt(description.substring(start + 1, end + 1));
            return newPages - oldPages;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Sum of pages deltas over PAGES_UPDATED events (unparseable = 0). */
    static int pagesDeltaSum(List<RequestEvent> events) {
        return pagesDeltaSum(events, "PAGES_UPDATED");
    }

    /** Sum of pages deltas over events of one type (unparseable = 0).
     *  The "old → new" description shape is shared by PAGES_UPDATED,
     *  OCR_UPDATED and TRANSLATION_UPDATED, so one parser serves all
     *  three phase metrics. */
    static int pagesDeltaSum(List<RequestEvent> events, String eventType) {
        if (events == null) {
            return 0;
        }
        int sum = 0;
        for (RequestEvent e : events) {
            if (!eventType.equals(e.getEventType())) {
                continue;
            }
            Integer delta = parsePagesDelta(e.getDescription());
            if (delta != null) {
                sum += delta;
            }
        }
        return sum;
    }

    /**
     * [start, end) of "today" (America/Chicago) as server-local
     * LocalDateTime bounds, matching how event createdAt values are
     * stored (LocalDateTime.now() in the JVM's zone).
     */
    static LocalDateTime[] chicagoTodayWindow() {
        LocalDate today = LocalDate.now(ADMIN_ZONE);
        ZonedDateTime start = today.atStartOfDay(ADMIN_ZONE);
        LocalDateTime from = start.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        return new LocalDateTime[]{from, from.plusDays(1)};
    }

    /** Pages delivered today: sum of today's PAGES_UPDATED deltas. */
    private int pagesDeliveredToday() {
        return pagesToday("PAGES_UPDATED");
    }

    /** Pages OCR'd today: sum of today's OCR_UPDATED deltas. */
    private int pagesOcrToday() {
        return pagesToday("OCR_UPDATED");
    }

    /** Pages translated today: sum of today's TRANSLATION_UPDATED deltas. */
    private int pagesTranslatedToday() {
        return pagesToday("TRANSLATION_UPDATED");
    }

    /** Sum of today's deltas for one phase event type (Chicago day). */
    private int pagesToday(String eventType) {
        LocalDateTime[] window = chicagoTodayWindow();
        List<RequestEvent> events = eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        eventType, window[0], window[1]);
        return pagesDeltaSum(events, eventType);
    }

    /**
     * [start, end) of an America/Chicago date range as server-local
     * LocalDateTime bounds, matching how event createdAt values are
     * stored (LocalDateTime.now() in the JVM's zone). Each bound is
     * converted independently so multi-day ranges stay correct
     * across DST changes.
     */
    static LocalDateTime[] chicagoRangeWindow(LocalDate startInclusive,
                                              LocalDate endExclusive) {
        LocalDateTime from = startInclusive.atStartOfDay(ADMIN_ZONE)
                .withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        LocalDateTime to = endExclusive.atStartOfDay(ADMIN_ZONE)
                .withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        return new LocalDateTime[]{from, to};
    }

    /** The America/Chicago calendar date of a server-local timestamp. */
    static LocalDate toChicagoDate(LocalDateTime serverLocal) {
        return serverLocal.atZone(ZoneId.systemDefault())
                .withZoneSameInstant(ADMIN_ZONE).toLocalDate();
    }

    /** Monday of the week containing the given date. */
    static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** Week bucket (0-based) of a Chicago date relative to the first
     *  Monday, or -1 when outside the 8-week trend window. */
    private static int trendWeekIndex(LocalDate chicagoDate, LocalDate firstMonday) {
        long weeks = ChronoUnit.WEEKS.between(firstMonday, mondayOf(chicagoDate));
        return weeks < 0 || weeks >= 8 ? -1 : (int) weeks;
    }

    /**
     * Weekly KPI trends over 8 Monday-start weeks beginning at
     * firstMonday: new requests by request date, completions by
     * completed date, pages delivered by PAGES_UPDATED event deltas.
     * All bucketing is by America/Chicago calendar date; timestamps
     * with no date (or events with no createdAt) are skipped.
     */
    static DashboardResponse.Trends buildTrends(List<BookRequest> requests,
                                                List<RequestEvent> events,
                                                LocalDate firstMonday) {
        List<String> labels = new ArrayList<>();
        long[] newCounts = new long[8];
        long[] completedCounts = new long[8];
        long[] pageCounts = new long[8];
        for (int i = 0; i < 8; i++) {
            labels.add(firstMonday.plusWeeks(i).toString());
        }
        if (requests != null) {
            for (BookRequest r : requests) {
                if (r.getRequestDate() != null) {
                    int idx = trendWeekIndex(toChicagoDate(r.getRequestDate()), firstMonday);
                    if (idx >= 0) {
                        newCounts[idx]++;
                    }
                }
                if (r.getStatus() == RequestStatus.COMPLETED
                        && r.getCompletedDate() != null) {
                    int idx = trendWeekIndex(toChicagoDate(r.getCompletedDate()), firstMonday);
                    if (idx >= 0) {
                        completedCounts[idx]++;
                    }
                }
            }
        }
        if (events != null) {
            for (RequestEvent e : events) {
                if (!"PAGES_UPDATED".equals(e.getEventType())
                        || e.getCreatedAt() == null) {
                    continue;
                }
                Integer delta = parsePagesDelta(e.getDescription());
                if (delta == null) {
                    continue;
                }
                int idx = trendWeekIndex(toChicagoDate(e.getCreatedAt()), firstMonday);
                if (idx >= 0) {
                    pageCounts[idx] += delta;
                }
            }
        }
        return new DashboardResponse.Trends(
                labels,
                boxedList(newCounts),
                boxedList(completedCounts),
                boxedList(pageCounts));
    }

    private static List<Long> boxedList(long[] values) {
        List<Long> list = new ArrayList<>(values.length);
        for (long v : values) {
            list.add(v);
        }
        return list;
    }

    /**
     * Activity heatmap: pages delivered per America/Chicago day for
     * the last {@code days} days ending today (default 182, clamped
     * to 30–366), zero-filled, oldest first.
     */
    @Transactional(readOnly = true)
    public List<HeatmapDayResponse> activityHeatmap(Integer daysParam) {
        return activityHeatmap(daysParam, null);
    }

    /**
     * Activity heatmap for one phase metric: "delivered" (default),
     * "ocr" or "translation" — daily sums of that phase's page-update
     * event deltas. An unknown metric is rejected with 400.
     */
    @Transactional(readOnly = true)
    public List<HeatmapDayResponse> activityHeatmap(Integer daysParam, String metric) {
        String eventType = heatmapEventType(metric);
        int days = daysParam == null ? 182
                : Math.max(30, Math.min(366, daysParam));
        LocalDate today = LocalDate.now(ADMIN_ZONE);
        LocalDate start = today.minusDays(days - 1L);
        LocalDateTime[] window = chicagoRangeWindow(start, today.plusDays(1));
        List<RequestEvent> events = eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
                        eventType, window[0], window[1]);
        Map<LocalDate, Long> sums = new HashMap<>();
        if (events != null) {
            for (RequestEvent e : events) {
                if (e.getCreatedAt() == null
                        || !eventType.equals(e.getEventType())) {
                    continue;
                }
                Integer delta = parsePagesDelta(e.getDescription());
                if (delta == null) {
                    continue;
                }
                sums.merge(toChicagoDate(e.getCreatedAt()), (long) delta, Long::sum);
            }
        }
        List<HeatmapDayResponse> result = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            LocalDate date = start.plusDays(i);
            result.add(new HeatmapDayResponse(
                    date.toString(), sums.getOrDefault(date, 0L)));
        }
        return result;
    }

    /** Event type behind a heatmap metric name (null/blank = delivered). */
    static String heatmapEventType(String metric) {
        if (metric == null || metric.isBlank()) {
            return "PAGES_UPDATED";
        }
        return switch (metric.trim().toLowerCase()) {
            case "delivered" -> "PAGES_UPDATED";
            case "ocr" -> "OCR_UPDATED";
            case "translation" -> "TRANSLATION_UPDATED";
            default -> throw new BadRequestException(
                    "Unknown heatmap metric \"" + metric
                            + "\". Use delivered, ocr or translation.");
        };
    }

    /** The daily page-delivery target, or null when none is set. */
    @Transactional(readOnly = true)
    public Integer getDailyTargetPages() {
        return getTargetPages(DAILY_TARGET_KEY);
    }

    /**
     * Set the daily page-delivery target. pages must be ≥ 0; 0 (or
     * null) clears the target. Returns the new target (null = cleared).
     */
    @Transactional
    public Integer setDailyTargetPages(Integer pages) {
        return setTargetPages(DAILY_TARGET_KEY, pages);
    }

    /** The daily OCR page target, or null when none is set. */
    @Transactional(readOnly = true)
    public Integer getDailyOcrTargetPages() {
        return getTargetPages(DAILY_OCR_TARGET_KEY);
    }

    /** The daily translation page target, or null when none is set. */
    @Transactional(readOnly = true)
    public Integer getDailyTranslationTargetPages() {
        return getTargetPages(DAILY_TRANSLATION_TARGET_KEY);
    }

    /** Both per-phase daily targets (null = unset). */
    @Transactional(readOnly = true)
    public PhaseTargetsResponse getPhaseTargets() {
        return new PhaseTargetsResponse(
                getDailyOcrTargetPages(), getDailyTranslationTargetPages());
    }

    /**
     * Set the per-phase daily targets. Each value is applied
     * independently: null leaves that target unchanged, 0 clears it,
     * a positive value sets it. Returns both targets after the update.
     */
    @Transactional
    public PhaseTargetsResponse setPhaseTargets(Integer ocrPages,
                                                Integer translationPages) {
        if (ocrPages != null) {
            setTargetPages(DAILY_OCR_TARGET_KEY, ocrPages);
        }
        if (translationPages != null) {
            setTargetPages(DAILY_TRANSLATION_TARGET_KEY, translationPages);
        }
        return getPhaseTargets();
    }

    private Integer getTargetPages(String key) {
        return settingRepository.findBySettingKey(key)
                .map(AppSetting::getSettingValue)
                .map(v -> {
                    try {
                        return Integer.valueOf(v.trim());
                    } catch (NumberFormatException | NullPointerException e) {
                        return null;
                    }
                })
                .orElse(null);
    }

    private Integer setTargetPages(String key, Integer pages) {
        if (pages != null && pages < 0) {
            throw new BadRequestException("pages cannot be negative.");
        }
        if (pages == null || pages == 0) {
            settingRepository.deleteBySettingKey(key);
            return null;
        }
        AppSetting setting = settingRepository.findBySettingKey(key)
                .orElseGet(() -> new AppSetting(key, null));
        setting.setSettingValue(String.valueOf(pages));
        settingRepository.save(setting);
        return pages;
    }

    /** The book pipeline in order (REJECTED is a terminal side-state). */
    private static final List<RequestStatus> PIPELINE = List.of(
            RequestStatus.NEW, RequestStatus.IN_PROGRESS, RequestStatus.OCR,
            RequestStatus.TRANSLATION, RequestStatus.PDF_GENERATION,
            RequestStatus.COMPLETED);

    /**
     * Phase bottleneck stats: per pipeline phase, the current book
     * count, the average days books spend in the phase (from
     * STATUS_CHANGED history) and — for OCR/Translation — the pages
     * still to process there.
     */
    @Transactional(readOnly = true)
    public List<PhaseStatResponse> phaseStats() {
        List<BookRequest> all = requestRepository.findAll().stream()
                .filter(r -> !r.isDeleted())
                .toList();
        List<RequestEvent> statusEvents =
                eventRepository.findByEventTypeOrderByCreatedAtAsc("STATUS_CHANGED");
        return buildPhaseStats(all, statusEvents, LocalDateTime.now());
    }

    /**
     * Build the per-phase stats from requests and their STATUS_CHANGED
     * events. Each book's phase timeline starts at its creation (in
     * the phase its first status change came from, or NEW when there
     * is no history); every status change closes the current phase
     * segment and opens the next; the final segment runs to
     * {@code now}. Averages are over distinct books that have been in
     * the phase. Pages remaining counts only books currently in the
     * OCR/Translation phase and excludes merged secondaries (their
     * pages arrive with the primary's book, like pendingPages).
     */
    static List<PhaseStatResponse> buildPhaseStats(List<BookRequest> requests,
                                                   List<RequestEvent> statusEvents,
                                                   LocalDateTime now) {
        Map<RequestStatus, Long> currentCounts = new HashMap<>();
        Map<RequestStatus, Double> totalDays = new HashMap<>();
        Map<RequestStatus, Long> measured = new HashMap<>();
        Map<RequestStatus, Long> pagesRemaining = new HashMap<>();
        for (RequestStatus s : PIPELINE) {
            currentCounts.put(s, 0L);
            totalDays.put(s, 0.0);
            measured.put(s, 0L);
            pagesRemaining.put(s, 0L);
        }
        Map<Long, List<RequestEvent>> eventsByRequest = new HashMap<>();
        if (statusEvents != null) {
            for (RequestEvent e : statusEvents) {
                if (!"STATUS_CHANGED".equals(e.getEventType())
                        || e.getCreatedAt() == null || e.getRequestId() == null) {
                    continue;
                }
                eventsByRequest.computeIfAbsent(e.getRequestId(),
                        k -> new ArrayList<>()).add(e);
            }
        }
        if (requests != null) {
            for (BookRequest r : requests) {
                if (r.isDeleted()) {
                    continue;
                }
                if (currentCounts.containsKey(r.getStatus())) {
                    currentCounts.merge(r.getStatus(), 1L, Long::sum);
                }
                if (r.getMergedIntoId() == null
                        && (r.getStatus() == RequestStatus.OCR
                                || r.getStatus() == RequestStatus.TRANSLATION)) {
                    int phasePages = r.getStatus() == RequestStatus.OCR
                            ? r.getPagesOcr() : r.getPagesTranslated();
                    int requested = r.getPagesRequested() == null
                            ? 0 : r.getPagesRequested();
                    pagesRemaining.merge(r.getStatus(),
                            (long) Math.max(0, requested - phasePages), Long::sum);
                }
                LocalDateTime start = r.getCreatedAt() != null
                        ? r.getCreatedAt() : r.getRequestDate();
                if (start == null || r.getId() == null) {
                    continue;
                }
                List<RequestEvent> bookEvents = new ArrayList<>(
                        eventsByRequest.getOrDefault(r.getId(), List.of()));
                bookEvents.sort(Comparator.comparing(RequestEvent::getCreatedAt));
                // Per-book days per phase (a book may revisit a phase).
                Map<RequestStatus, Double> bookDays = new HashMap<>();
                RequestStatus current = null;
                LocalDateTime entry = start;
                boolean sawChange = false;
                for (RequestEvent e : bookEvents) {
                    RequestStatus[] change = parseStatusChange(e.getDescription());
                    if (change == null || change[1] == null) {
                        continue;
                    }
                    if (current == null) {
                        // The book started in the phase this first
                        // change came from (NEW for ordinary books,
                        // the backfilled status for admin-created ones).
                        current = change[0] != null ? change[0] : RequestStatus.NEW;
                    }
                    bookDays.merge(current, segmentDays(entry, e.getCreatedAt()),
                            Double::sum);
                    current = change[1];
                    entry = e.getCreatedAt();
                    sawChange = true;
                }
                if (!sawChange) {
                    // No usable history: the book has sat in its current
                    // status since creation.
                    current = r.getStatus();
                }
                bookDays.merge(current, segmentDays(entry, now), Double::sum);
                for (Map.Entry<RequestStatus, Double> seg : bookDays.entrySet()) {
                    if (!totalDays.containsKey(seg.getKey())) {
                        continue; // REJECTED is not a pipeline phase
                    }
                    totalDays.merge(seg.getKey(), seg.getValue(), Double::sum);
                    measured.merge(seg.getKey(), 1L, Long::sum);
                }
            }
        }
        List<PhaseStatResponse> result = new ArrayList<>();
        for (RequestStatus s : PIPELINE) {
            long books = measured.getOrDefault(s, 0L);
            Double avg = books == 0 ? null
                    : Math.round(totalDays.getOrDefault(s, 0.0) / books * 10.0) / 10.0;
            result.add(new PhaseStatResponse(
                    s.name(),
                    currentCounts.getOrDefault(s, 0L),
                    avg,
                    books,
                    pagesRemaining.getOrDefault(s, 0L)));
        }
        return result;
    }

    /** Fractional days between two timestamps, never negative. */
    private static double segmentDays(LocalDateTime from, LocalDateTime to) {
        if (from == null || to == null || !to.isAfter(from)) {
            return 0.0;
        }
        return Duration.between(from, to).toMinutes() / 1440.0;
    }

    /**
     * Parse a STATUS_CHANGED description into [oldStatus, newStatus]
     * (either may be null when unparseable). Handles the plain form
     * ("Status: OCR → Translation"), the bulk form ("Bulk update —
     * Status: ...") and the merged-completion form ("Status: OCR →
     * Completed (merged into \"...\")"). Returns null when the text
     * is not a status change at all.
     */
    static RequestStatus[] parseStatusChange(String description) {
        if (description == null) {
            return null;
        }
        int marker = description.indexOf("Status: ");
        if (marker < 0) {
            return null;
        }
        String rest = description.substring(marker + "Status: ".length());
        int arrow = rest.indexOf('→');
        if (arrow < 0) {
            return null;
        }
        RequestStatus oldStatus = parseStatusLabel(rest.substring(0, arrow).trim());
        String newText = rest.substring(arrow + 1).trim();
        int mergedSuffix = newText.indexOf(" (merged into");
        if (mergedSuffix >= 0) {
            newText = newText.substring(0, mergedSuffix).trim();
        }
        RequestStatus newStatus = parseStatusLabel(newText);
        if (oldStatus == null && newStatus == null) {
            return null;
        }
        return new RequestStatus[]{oldStatus, newStatus};
    }

    /** Inverse of {@link #label(RequestStatus)}; null when unknown. */
    static RequestStatus parseStatusLabel(String text) {
        if (text == null) {
            return null;
        }
        return switch (text.trim()) {
            case "New" -> RequestStatus.NEW;
            case "In Progress" -> RequestStatus.IN_PROGRESS;
            case "OCR" -> RequestStatus.OCR;
            case "Translation" -> RequestStatus.TRANSLATION;
            case "PDF Generation" -> RequestStatus.PDF_GENERATION;
            case "Rejected" -> RequestStatus.REJECTED;
            case "Completed" -> RequestStatus.COMPLETED;
            default -> null;
        };
    }

    private static String preview(String text) {
        String t = text.trim();
        return t.length() > 120 ? t.substring(0, 120) + "…" : t;
    }

    /**
     * Duplicate guard: same user + same title (case-insensitive) on a
     * non-rejected request. Skipped when force is true ("add anyway").
     */
    private void checkDuplicate(Long userId, String bookTitle, Boolean force) {
        checkDuplicate(userId, bookTitle, force, null);
    }

    private void checkDuplicate(Long userId, String bookTitle, Boolean force, Long excludeId) {
        if (Boolean.TRUE.equals(force)) {
            return;
        }
        var existing = requestRepository
                .findByUserIdAndBookTitleIgnoreCase(userId, bookTitle.trim()).stream()
                .filter(r -> !r.isDeleted())
                .filter(r -> r.getStatus() != RequestStatus.REJECTED)
                .filter(r -> excludeId == null || !excludeId.equals(r.getId()))
                .findFirst();
        if (existing.isPresent()) {
            BookRequest e = existing.get();
            throw new ConflictException("A request for '" + e.getBookTitle()
                    + "' already exists for this user (status: " + label(e.getStatus())
                    + ", requested " + e.getRequestDate().toLocalDate()
                    + "). Submit again to add it anyway.");
        }
    }

    @Transactional
    public BookRequestResponse createRequest(AppUser user, CreateBookRequestRequest dto) {
        checkDuplicate(user.getId(), dto.bookTitle(), dto.force());
        BookRequest request = new BookRequest(
                user,
                dto.personName(),
                dto.email(),
                dto.bookTitle(),
                dto.pagesRequested(),
                dto.bookLink(),
                dto.notes());
        if (dto.language() != null && !dto.language().isBlank()) {
            request.setLanguage(dto.language().trim());
        }
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "CREATED", "Request created by " + user.getDisplayName());
        notificationService.notify(NotificationService.NEW_REQUEST,
                user.getDisplayName() + " requested \"" + saved.getBookTitle() + "\"",
                saved.getId(), saved.getBookTitle(), user.getDisplayName());
        return toResponse(saved);
    }

    /** Only the caller's own requests, newest first. */
    @Transactional(readOnly = true)
    public List<BookRequestResponse> myRequests(AppUser user) {
        return toResponses(requestRepository
                .findByUserIdAndDeletedFalseOrderByCreatedAtDesc(user.getId()));
    }

    /** Admin work queue: priority requests first, then oldest first. */
    @Transactional(readOnly = true)
    public List<AdminBookRequestResponse> allRequests() {
        return toAdminResponses(requestRepository
                .findAllByDeletedFalseOrderByPriorityDescRequestDateAscCreatedAtAsc());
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
        checkDuplicate(user.getId(), dto.bookTitle(), dto.force());
        int delivered = dto.pagesDelivered() == null ? 0 : dto.pagesDelivered();
        int ocrPages = dto.pagesOcr() == null ? 0 : dto.pagesOcr();
        int translatedPages = dto.pagesTranslated() == null ? 0 : dto.pagesTranslated();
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
        request.setPagesOcr(ocrPages);
        request.setPagesTranslated(translatedPages);
        RequestStatus status = dto.status() == null ? RequestStatus.NEW : dto.status();
        request.setStatus(status);
        if (status == RequestStatus.COMPLETED) {
            if (delivered == 0 && dto.pagesRequested() != null) {
                request.setPagesDelivered(dto.pagesRequested());
            }
            if (ocrPages == 0 && dto.pagesRequested() != null) {
                request.setPagesOcr(dto.pagesRequested());
            }
            if (translatedPages == 0 && dto.pagesRequested() != null) {
                request.setPagesTranslated(dto.pagesRequested());
            }
            request.setCompletedDate(dto.completedDate() != null
                    ? dto.completedDate().atStartOfDay()
                    : request.getRequestDate());
        }
        if (dto.priority() != null) {
            request.setPriority(dto.priority());
        }
        if (dto.dueDate() != null) {
            request.setDueDate(dto.dueDate().atStartOfDay());
        }
        if (dto.coverImageUrl() != null && !dto.coverImageUrl().isBlank()) {
            request.setCoverImageUrl(dto.coverImageUrl().trim());
        }
        if (dto.category() != null && !dto.category().isBlank()) {
            request.setCategory(dto.category().trim());
        }
        if (dto.language() != null && !dto.language().isBlank()) {
            request.setLanguage(dto.language().trim());
        }
        if (dto.generatedBookName() != null && !dto.generatedBookName().isBlank()) {
            request.setGeneratedBookName(dto.generatedBookName().trim());
        }
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "CREATED", "Request added by admin for " + user.getDisplayName());
        return toAdminResponse(saved);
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
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "EDITED", completedDate == null
                ? "Completed date cleared"
                : "Completed date set to " + completedDate);
        return toAdminResponse(saved);
    }

    /** Admin dashboard: progress counts, page totals, per-user summary,
     *  recent requests and a 6-month trend. */
    @Transactional(readOnly = true)
    public DashboardResponse dashboard() {
        return dashboard(null, null);
    }

    /**
     * Admin dashboard, optionally scoped to a request-date range
     * [from, to] (either bound may be null). When a range is given,
     * the period aggregates — status counts, totals, pages
     * requested/delivered, completion percents, per-user summary,
     * monthly series, category/language counts, average completion
     * time and recent requests — cover only requests whose request
     * date falls in the range. Current-state figures (pending pages,
     * overdue, due this week, updated today, stale, waiting longest,
     * forecast, daily target, weekly trends) always reflect the
     * whole queue regardless of range.
     */
    @Transactional(readOnly = true)
    public DashboardResponse dashboard(LocalDate from, LocalDate to) {
        List<BookRequest> all = requestRepository.findAll().stream()
                .filter(r -> !r.isDeleted())
                .toList();
        boolean ranged = from != null || to != null;
        List<BookRequest> scoped = ranged
                ? all.stream().filter(r -> inRange(r, from, to)).toList()
                : all;
        long pagesRequested = scoped.stream()
                .mapToLong(r -> r.getPagesRequested() == null ? 0 : r.getPagesRequested())
                .sum();
        // Pages count toward delivered totals only when the book is
        // marked COMPLETED (OCR/in-progress pages don't count yet).
        long pagesDelivered = completedPagesDelivered(scoped);
        long total = scoped.size();
        long completedCount = countStatus(scoped, RequestStatus.COMPLETED);
        int completionPercent = total == 0 ? 0
                : (int) Math.round(completedCount * 100.0 / total);
        int pagesPercent = pagesRequested == 0 ? 0
                : (int) Math.round(pagesDelivered * 100.0 / pagesRequested);

        // Per-user summary (every user, even with zero requests).
        Map<Long, List<BookRequest>> byUser = scoped.stream()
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
                            countStatus(mine, RequestStatus.TRANSLATION),
                            countStatus(mine, RequestStatus.PDF_GENERATION),
                            countStatus(mine, RequestStatus.COMPLETED),
                            countStatus(mine, RequestStatus.REJECTED),
                            mine.stream().mapToLong(
                                    r -> r.getPagesRequested() == null ? 0 : r.getPagesRequested()).sum(),
                            completedPagesDelivered(mine));
                })
                .toList();

        // Monthly trend (by request date), oldest first. Without a
        // range: the last 6 calendar months. With a range: the
        // months overlapping the range (at most the last 12 of them).
        List<DashboardResponse.MonthCount> monthly = new ArrayList<>();
        List<DashboardResponse.MonthPages> monthlyPages = new ArrayList<>();
        YearMonth current = YearMonth.now();
        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("yyyy-MM");
        YearMonth endYm = ranged && to != null ? YearMonth.from(to) : current;
        YearMonth startYm;
        if (!ranged) {
            startYm = current.minusMonths(5);
        } else if (from != null) {
            startYm = YearMonth.from(from);
            if (startYm.isBefore(endYm.minusMonths(11))) {
                startYm = endYm.minusMonths(11);
            }
        } else {
            startYm = endYm.minusMonths(5);
        }
        for (YearMonth ym = startYm; !ym.isAfter(endYm); ym = ym.plusMonths(1)) {
            final YearMonth month = ym;
            List<BookRequest> inMonth = scoped.stream()
                    .filter(r -> YearMonth.from(r.getRequestDate()).equals(month))
                    .toList();
            monthly.add(new DashboardResponse.MonthCount(ym.format(monthFmt), inMonth.size()));
            monthlyPages.add(new DashboardResponse.MonthPages(
                    ym.format(monthFmt),
                    inMonth.stream().mapToLong(
                            r -> r.getPagesRequested() == null ? 0 : r.getPagesRequested()).sum(),
                    completedPagesDelivered(inMonth)));
        }

        // Average days from request to completion (completed with a date).
        Double avgCompletionDays = scoped.stream()
                .filter(r -> r.getStatus() == RequestStatus.COMPLETED
                        && r.getCompletedDate() != null)
                .mapToLong(r -> java.time.Duration.between(
                        r.getRequestDate(), r.getCompletedDate()).toDays())
                .average()
                .stream().boxed().findFirst().orElse(null);

        // Pages still to deliver on open (not completed/rejected) requests.
        // Merged secondaries don't count — their pages arrive with the
        // primary's book, so counting them would double-count the work.
        long pendingPages = all.stream()
                .filter(r -> r.getStatus() == RequestStatus.NEW
                        || r.getStatus() == RequestStatus.IN_PROGRESS
                        || r.getStatus() == RequestStatus.OCR
                        || r.getStatus() == RequestStatus.TRANSLATION
                        || r.getStatus() == RequestStatus.PDF_GENERATION)
                .filter(r -> r.getMergedIntoId() == null)
                .mapToLong(r -> Math.max(0,
                        (r.getPagesRequested() == null ? 0 : r.getPagesRequested())
                                - r.getPagesDelivered()))
                .sum();

        // Oldest open requests (waiting longest).
        List<AdminBookRequestResponse> oldestPending = toAdminResponses(all.stream()
                .filter(r -> r.getStatus() == RequestStatus.NEW
                        || r.getStatus() == RequestStatus.IN_PROGRESS
                        || r.getStatus() == RequestStatus.OCR
                        || r.getStatus() == RequestStatus.TRANSLATION
                        || r.getStatus() == RequestStatus.PDF_GENERATION)
                .sorted(java.util.Comparator.comparing(BookRequest::getRequestDate))
                .limit(5)
                .toList());

        // Overdue: open requests past their due date, most overdue first.
        LocalDateTime now = LocalDateTime.now();
        List<BookRequest> overdue = all.stream()
                .filter(r -> r.getDueDate() != null
                        && r.getDueDate().isBefore(now)
                        && r.getStatus() != RequestStatus.COMPLETED
                        && r.getStatus() != RequestStatus.REJECTED)
                .sorted(java.util.Comparator.comparing(BookRequest::getDueDate))
                .toList();
        List<AdminBookRequestResponse> overdueRequests = toAdminResponses(overdue.stream()
                .limit(8)
                .toList());

        // Due this week: open requests due in the next 7 days.
        List<AdminBookRequestResponse> dueThisWeek = toAdminResponses(all.stream()
                .filter(r -> r.getDueDate() != null
                        && !r.getDueDate().isBefore(now.toLocalDate().atStartOfDay())
                        && !r.getDueDate().isAfter(now.plusDays(7))
                        && r.getStatus() != RequestStatus.COMPLETED
                        && r.getStatus() != RequestStatus.REJECTED)
                .sorted(java.util.Comparator.comparing(BookRequest::getDueDate))
                .limit(8)
                .toList());

        // Updated today: anything touched since midnight, newest first.
        LocalDateTime startOfDay = now.toLocalDate().atStartOfDay();
        List<AdminBookRequestResponse> updatedToday = toAdminResponses(all.stream()
                .filter(r -> r.getUpdatedAt() != null && !r.getUpdatedAt().isBefore(startOfDay))
                .sorted(java.util.Comparator.comparing(BookRequest::getUpdatedAt).reversed())
                .limit(8)
                .toList());

        // Stale: open requests untouched for 14+ days, stalest first.
        LocalDateTime staleBefore = now.minusDays(14);
        List<BookRequest> stale = all.stream()
                .filter(r -> (r.getStatus() == RequestStatus.NEW
                        || r.getStatus() == RequestStatus.IN_PROGRESS
                        || r.getStatus() == RequestStatus.OCR
                        || r.getStatus() == RequestStatus.TRANSLATION
                        || r.getStatus() == RequestStatus.PDF_GENERATION)
                        && r.getUpdatedAt() != null
                        && r.getUpdatedAt().isBefore(staleBefore))
                .sorted(java.util.Comparator.comparing(BookRequest::getUpdatedAt))
                .toList();
        List<AdminBookRequestResponse> staleRequests = toAdminResponses(stale.stream()
                .limit(8)
                .toList());

        // Requests by category (blank category counts as "Other").
        Map<String, List<BookRequest>> byCategory = scoped.stream()
                .collect(Collectors.groupingBy(r -> r.getCategory() == null
                        || r.getCategory().isBlank() ? "Other" : r.getCategory().trim()));
        List<DashboardResponse.CategoryCount> categoryCounts = byCategory.entrySet().stream()
                .map(e -> new DashboardResponse.CategoryCount(
                        e.getKey(),
                        e.getValue().size(),
                        countStatus(e.getValue(), RequestStatus.COMPLETED)))
                .sorted(java.util.Comparator.comparingLong(
                        DashboardResponse.CategoryCount::total).reversed())
                .toList();

        // Requests by book language (blank language counts as "Other").
        Map<String, List<BookRequest>> byLanguage = scoped.stream()
                .collect(Collectors.groupingBy(r -> r.getLanguage() == null
                        || r.getLanguage().isBlank() ? "Other" : r.getLanguage().trim()));
        List<DashboardResponse.LanguageCount> languageCounts = byLanguage.entrySet().stream()
                .map(e -> new DashboardResponse.LanguageCount(
                        e.getKey(),
                        e.getValue().size(),
                        countStatus(e.getValue(), RequestStatus.COMPLETED)))
                .sorted(java.util.Comparator.comparingLong(
                        DashboardResponse.LanguageCount::total).reversed())
                .toList();

        List<AdminBookRequestResponse> recent = ranged
                ? toAdminResponses(scoped.stream()
                        .sorted(java.util.Comparator.comparing(
                                BookRequest::getCreatedAt,
                                java.util.Comparator.nullsLast(
                                        java.util.Comparator.reverseOrder())))
                        .limit(8)
                        .toList())
                : toAdminResponses(requestRepository
                        .findTop8ByDeletedFalseOrderByCreatedAtDesc());

        // Queue completion forecast: delivery pace over the last 30 days
        // (pages of books COMPLETED in that window / 30) vs pending pages.
        double pagesPerDay = recentPagesPerDay(all, now);
        LocalDate estimatedClearDate = pagesPerDay > 0
                ? now.toLocalDate().plusDays((long) Math.ceil(pendingPages / pagesPerDay))
                : null;
        DashboardResponse.Forecast forecast = new DashboardResponse.Forecast(
                pagesPerDay, pendingPages, estimatedClearDate);

        // Weekly KPI trends: last 8 Monday-start weeks (Chicago).
        LocalDate firstMonday = mondayOf(LocalDate.now(ADMIN_ZONE)).minusWeeks(7);
        LocalDateTime[] trendWindow = chicagoRangeWindow(
                firstMonday, firstMonday.plusWeeks(8));
        List<RequestEvent> trendEvents = eventRepository
                .findByEventTypeAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(
                        "PAGES_UPDATED", trendWindow[0], trendWindow[1]);
        DashboardResponse.Trends trends = buildTrends(all, trendEvents, firstMonday);

        // Phase page totals are current-state figures (like pending
        // pages): OCR/translation progress matters for in-flight
        // books, so they sum over every non-deleted book regardless
        // of the dashboard date range.
        long totalPagesOcr = all.stream().mapToLong(BookRequest::getPagesOcr).sum();
        long totalPagesTranslated = all.stream()
                .mapToLong(BookRequest::getPagesTranslated).sum();

        return new DashboardResponse(
                total,
                countStatus(scoped, RequestStatus.NEW),
                countStatus(scoped, RequestStatus.IN_PROGRESS),
                countStatus(scoped, RequestStatus.OCR),
                completedCount,
                countStatus(scoped, RequestStatus.REJECTED),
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
                oldestPending,
                overdue.size(),
                overdueRequests,
                dueThisWeek,
                updatedToday,
                stale.size(),
                staleRequests,
                categoryCounts,
                languageCounts,
                forecast,
                getDailyTargetPages(),
                pagesDeliveredToday(),
                from,
                to,
                trends,
                countStatus(scoped, RequestStatus.TRANSLATION),
                countStatus(scoped, RequestStatus.PDF_GENERATION),
                totalPagesOcr,
                totalPagesTranslated,
                pagesOcrToday(),
                pagesTranslatedToday(),
                getDailyOcrTargetPages(),
                getDailyTranslationTargetPages());
    }

    /** True when the request's request date falls in [from, to]
     *  (either bound may be null for an open end). */
    private static boolean inRange(BookRequest r, LocalDate from, LocalDate to) {
        if (r.getRequestDate() == null) {
            return false;
        }
        LocalDate date = r.getRequestDate().toLocalDate();
        return (from == null || !date.isBefore(from))
                && (to == null || !date.isAfter(to));
    }

    /**
     * Recent delivery pace: pages of books COMPLETED in the last 30
     * days divided by 30, rounded to one decimal.
     */
    private double recentPagesPerDay(List<BookRequest> all, LocalDateTime now) {
        LocalDateTime thirtyDaysAgo = now.minusDays(30);
        long recentDelivered = all.stream()
                .filter(r -> r.getStatus() == RequestStatus.COMPLETED
                        && r.getCompletedDate() != null
                        && !r.getCompletedDate().isBefore(thirtyDaysAgo)
                        && !r.getCompletedDate().isAfter(now))
                .mapToLong(BookRequest::getPagesDelivered)
                .sum();
        return Math.round(recentDelivered / 30.0 * 10.0) / 10.0;
    }

    /**
     * "Plan my day": pick open, unmerged books in worklist priority
     * order (priority → overdue → due within 7 days → stale → oldest)
     * until their remaining pages reach the target, including the
     * book that crosses the line.
     */
    @Transactional(readOnly = true)
    public PlanTodayResponse planToday(Integer pagesParam) {
        int target = resolvePlanTarget(pagesParam);
        LocalDateTime now = LocalDateTime.now();
        List<BookRequest> open = new ArrayList<>(openQueue());
        open.sort(planOrder(now));
        List<BookRequest> picked = new ArrayList<>();
        int planned = 0;
        for (BookRequest r : open) {
            picked.add(r);
            planned += remainingPages(r);
            if (planned >= target) {
                break;
            }
        }
        return new PlanTodayResponse(target, planned, toAdminResponses(picked));
    }

    /** Plan target: explicit pages → daily target → recent pace → 500. */
    private int resolvePlanTarget(Integer pagesParam) {
        if (pagesParam != null && pagesParam > 0) {
            return pagesParam;
        }
        Integer dailyTarget = getDailyTargetPages();
        if (dailyTarget != null && dailyTarget > 0) {
            return dailyTarget;
        }
        List<BookRequest> all = requestRepository.findAll().stream()
                .filter(r -> !r.isDeleted())
                .toList();
        long pace = Math.round(recentPagesPerDay(all, LocalDateTime.now()));
        return pace > 0 ? (int) pace : 500;
    }

    /** Worklist priority tier for plan ordering (lower = sooner). */
    private static int planTier(BookRequest r, LocalDateTime now) {
        if (r.isPriority()) {
            return 0;
        }
        if (r.getDueDate() != null && r.getDueDate().isBefore(now)) {
            return 1;
        }
        if (r.getDueDate() != null && !r.getDueDate().isAfter(now.plusDays(7))) {
            return 2;
        }
        if (r.getUpdatedAt() != null && r.getUpdatedAt().isBefore(now.minusDays(14))) {
            return 3;
        }
        return 4;
    }

    private static Comparator<BookRequest> planOrder(LocalDateTime now) {
        return Comparator.comparingInt((BookRequest r) -> planTier(r, now))
                .thenComparing(BookRequest::getRequestDate,
                        Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(BookRequest::getId,
                        Comparator.nullsLast(Comparator.naturalOrder()));
    }

    private static int remainingPages(BookRequest r) {
        int requested = r.getPagesRequested() == null ? 0 : r.getPagesRequested();
        return Math.max(0, requested - r.getPagesDelivered());
    }

    private long countStatus(List<BookRequest> requests, RequestStatus status) {
        return requests.stream().filter(r -> r.getStatus() == status).count();
    }

    /**
     * Delivered-page totals count only COMPLETED books — pages entered
     * on OCR / in-progress books are work in progress, not delivered.
     */
    static long completedPagesDelivered(List<BookRequest> requests) {
        return requests.stream()
                .filter(r -> r.getStatus() == RequestStatus.COMPLETED)
                .mapToLong(BookRequest::getPagesDelivered)
                .sum();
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
        RequestStatus oldStatus = request.getStatus();
        int oldPages = request.getPagesDelivered();
        int oldOcrPages = request.getPagesOcr();
        int oldTranslatedPages = request.getPagesTranslated();
        boolean oldPriority = request.isPriority();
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
        if (dto.pagesOcr() != null) {
            request.setPagesOcr(dto.pagesOcr());
        } else if (status == RequestStatus.COMPLETED && request.getPagesOcr() == 0
                && dto.pagesRequested() != null) {
            request.setPagesOcr(dto.pagesRequested());
        }
        if (dto.pagesTranslated() != null) {
            request.setPagesTranslated(dto.pagesTranslated());
        } else if (status == RequestStatus.COMPLETED && request.getPagesTranslated() == 0
                && dto.pagesRequested() != null) {
            request.setPagesTranslated(dto.pagesRequested());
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
        request.setDueDate(dto.dueDate() == null ? null : dto.dueDate().atStartOfDay());
        request.setCoverImageUrl(dto.coverImageUrl() == null || dto.coverImageUrl().isBlank()
                ? null : dto.coverImageUrl().trim());
        request.setCategory(dto.category() == null || dto.category().isBlank()
                ? null : dto.category().trim());
        request.setLanguage(dto.language() == null || dto.language().isBlank()
                ? null : dto.language().trim());
        String oldGeneratedBookName = request.getGeneratedBookName();
        request.setGeneratedBookName(dto.generatedBookName() == null
                || dto.generatedBookName().isBlank()
                ? null : dto.generatedBookName().trim());
        Long oldAssigneeId = request.getAssigneeId();
        AppUser newAssignee = validateAssignee(dto.assigneeId());
        request.setAssigneeId(dto.assigneeId());
        BookRequest saved = requestRepository.save(request);
        boolean logged = false;
        if (status != oldStatus) {
            logEvent(saved, "STATUS_CHANGED",
                    "Status: " + label(oldStatus) + " → " + label(status));
            logged = true;
            if (status != RequestStatus.COMPLETED) {
                emailService.sendStatusEmail(saved, label(oldStatus), label(status));
            }
        }
        if (saved.getPagesDelivered() != oldPages) {
            logEvent(saved, "PAGES_UPDATED",
                    "Pages delivered: " + oldPages + " → " + saved.getPagesDelivered());
            logged = true;
        }
        if (saved.getPagesOcr() != oldOcrPages) {
            logEvent(saved, "OCR_UPDATED",
                    "Pages OCR'd: " + oldOcrPages + " → " + saved.getPagesOcr());
            logged = true;
        }
        if (saved.getPagesTranslated() != oldTranslatedPages) {
            logEvent(saved, "TRANSLATION_UPDATED",
                    "Pages translated: " + oldTranslatedPages + " → "
                            + saved.getPagesTranslated());
            logged = true;
        }
        if (saved.isPriority() != oldPriority) {
            logEvent(saved, "PRIORITY_CHANGED",
                    "Priority: " + (oldPriority ? "Yes" : "No") + " → "
                            + (saved.isPriority() ? "Yes" : "No"));
            logged = true;
        }
        if (!java.util.Objects.equals(oldGeneratedBookName, saved.getGeneratedBookName())) {
            logEvent(saved, "EDITED", saved.getGeneratedBookName() == null
                    ? "Generated book name cleared"
                    : "Generated book name set to \"" + saved.getGeneratedBookName() + "\"");
            logged = true;
        }
        if (!java.util.Objects.equals(oldAssigneeId, saved.getAssigneeId())) {
            logEvent(saved, "EDITED", newAssignee == null
                    ? "Assignment cleared"
                    : "Assigned to " + newAssignee.getDisplayName());
            logged = true;
        }
        if (!logged) {
            logEvent(saved, "EDITED", "Details edited");
        }
        if (!wasCompleted && status == RequestStatus.COMPLETED) {
            emailService.sendCompletionEmail(saved);
            propagateCompletionToMerged(saved);
        }
        return toAdminResponse(saved);
    }

    @Transactional
    public AdminBookRequestResponse updateStatus(Long id, RequestStatus newStatus) {
        return applyStatusChange(getRequest(id), newStatus);
    }

    /**
     * The one status-change path (also used by batch-complete):
     * completing stamps the completed date, auto-fills delivered
     * pages from the requested count, logs the change, emails the
     * requester and completes merged secondaries.
     */
    private AdminBookRequestResponse applyStatusChange(BookRequest request,
                                                       RequestStatus newStatus) {
        boolean wasCompleted = request.getStatus() == RequestStatus.COMPLETED;
        RequestStatus oldStatus = request.getStatus();
        if (newStatus == RequestStatus.COMPLETED) {
            if (request.getStatus() != RequestStatus.COMPLETED) {
                request.setCompletedDate(LocalDateTime.now());
            }
            // A completed book counts as fully delivered unless the admin
            // adjusts the number afterwards.
            if (request.getPagesRequested() != null) {
                request.setPagesDelivered(request.getPagesRequested());
            }
            // Same for the OCR/translation phases, but only when they
            // were never tracked (still 0) — an explicit count entered
            // by the admin is kept.
            if (request.getPagesOcr() == 0 && request.getPagesRequested() != null) {
                request.setPagesOcr(request.getPagesRequested());
            }
            if (request.getPagesTranslated() == 0 && request.getPagesRequested() != null) {
                request.setPagesTranslated(request.getPagesRequested());
            }
        } else {
            request.setCompletedDate(null);
        }
        request.setStatus(newStatus);
        BookRequest saved = requestRepository.save(request);
        if (newStatus != oldStatus) {
            logEvent(saved, "STATUS_CHANGED",
                    "Status: " + label(oldStatus) + " → " + label(newStatus));
            if (newStatus != RequestStatus.COMPLETED) {
                emailService.sendStatusEmail(saved, label(oldStatus), label(newStatus));
            }
        }
        if (!wasCompleted && newStatus == RequestStatus.COMPLETED) {
            emailService.sendCompletionEmail(saved);
            propagateCompletionToMerged(saved);
        }
        return toAdminResponse(saved);
    }

    /**
     * Complete many books at once with one shared book link and/or
     * generated book name (e.g. one PDF covering several requests).
     * The link/name are set first so the completion email includes
     * them, then each book goes through the normal completion path
     * (auto-filled pages, completed date, email, merge propagation).
     * Already-completed books are returned unchanged; unknown ids are
     * skipped, like bulk update.
     */
    @Transactional
    public List<AdminBookRequestResponse> batchComplete(BatchCompleteRequest dto) {
        if (dto.ids() == null || dto.ids().isEmpty()) {
            throw new BadRequestException("ids must not be empty.");
        }
        String bookLink = dto.bookLink() == null || dto.bookLink().isBlank()
                ? null : dto.bookLink().trim();
        String generatedBookName = dto.generatedBookName() == null
                || dto.generatedBookName().isBlank()
                ? null : dto.generatedBookName().trim();
        List<AdminBookRequestResponse> result = new ArrayList<>();
        for (Long id : dto.ids()) {
            var found = requestRepository.findById(id);
            if (found.isEmpty()) {
                continue;
            }
            BookRequest request = found.get();
            if (request.getStatus() == RequestStatus.COMPLETED) {
                result.add(toAdminResponse(request));
                continue;
            }
            if (bookLink != null) {
                request.setBookLink(bookLink);
            }
            if (generatedBookName != null) {
                request.setGeneratedBookName(generatedBookName);
            }
            AdminBookRequestResponse completed =
                    applyStatusChange(request, RequestStatus.COMPLETED);
            if (bookLink != null) {
                logEvent(request, "EDITED", "Book link set to \"" + bookLink + "\"");
            }
            if (generatedBookName != null) {
                logEvent(request, "EDITED",
                        "Generated book name set to \"" + generatedBookName + "\"");
            }
            result.add(completed);
        }
        return result;
    }

    /**
     * Complete an open request by reusing an already-completed book
     * for the same title: copy the source's book link, generated book
     * name and attached files, then run the normal completion path
     * (auto-filled pages, completed date, completion email to the
     * requester, merge propagation). The titles must match under the
     * same fuzzy rule as merge suggestions.
     */
    @Transactional
    public AdminBookRequestResponse reuseCompleted(Long id, Long sourceId) {
        BookRequest target = getRequest(id);
        BookRequest source = getRequest(sourceId);
        if (target.isDeleted() || !OPEN_STATUSES.contains(target.getStatus())) {
            throw new BadRequestException(
                    "Only open requests can reuse a completed book.");
        }
        if (target.getMergedIntoId() != null) {
            throw new BadRequestException(
                    "A merged request cannot reuse a completed book; "
                            + "it completes with its primary.");
        }
        if (source.isDeleted() || source.getStatus() != RequestStatus.COMPLETED) {
            throw new BadRequestException("The source book must be completed.");
        }
        if (!titlesSimilar(target.getBookTitle(), source.getBookTitle())) {
            throw new BadRequestException(
                    "\"" + source.getBookTitle() + "\" does not match \""
                            + target.getBookTitle()
                            + "\". Only the same book can be reused.");
        }
        // Copy only what the source actually has, so a files-only
        // source never wipes a link the admin already set.
        if (source.getBookLink() != null && !source.getBookLink().isBlank()) {
            target.setBookLink(source.getBookLink());
        }
        if (source.getGeneratedBookName() != null
                && !source.getGeneratedBookName().isBlank()) {
            target.setGeneratedBookName(source.getGeneratedBookName());
        }
        List<BookFile> sourceFiles =
                fileRepository.findByRequestIdOrderByCreatedAtAsc(source.getId());
        if (sourceFiles != null) {
            for (BookFile file : sourceFiles) {
                fileRepository.save(
                        new BookFile(target.getId(), file.getLabel(), file.getUrl()));
            }
        }
        AdminBookRequestResponse completed =
                applyStatusChange(target, RequestStatus.COMPLETED);
        logEvent(target, "REUSED_COMPLETED",
                "Reused completed book #" + source.getId());
        return completed;
    }

    /** Next pipeline phase when the book's current phase is 100%
     *  done (OCR → Translation, Translation → PDF Generation), else
     *  null. Books without a requested page count never qualify. */
    private static RequestStatus nextPhaseIfReady(BookRequest r) {
        Integer requested = r.getPagesRequested();
        if (requested == null || requested <= 0) {
            return null;
        }
        if (r.getStatus() == RequestStatus.OCR && r.getPagesOcr() >= requested) {
            return RequestStatus.TRANSLATION;
        }
        if (r.getStatus() == RequestStatus.TRANSLATION
                && r.getPagesTranslated() >= requested) {
            return RequestStatus.PDF_GENERATION;
        }
        return null;
    }

    /**
     * Books ready to advance: OCR books with every page OCR'd and
     * Translation books with every page translated, in queue order.
     */
    @Transactional(readOnly = true)
    public List<AdvanceSuggestionResponse> advanceSuggestions() {
        List<AdvanceSuggestionResponse> result = new ArrayList<>();
        for (BookRequest r : openQueue()) {
            RequestStatus next = nextPhaseIfReady(r);
            if (next == null) {
                continue;
            }
            int phasePages = r.getStatus() == RequestStatus.OCR
                    ? r.getPagesOcr() : r.getPagesTranslated();
            int percent = (int) Math.round(phasePages * 100.0 / r.getPagesRequested());
            result.add(new AdvanceSuggestionResponse(
                    r.getId(), r.getBookTitle(), r.getStatus().name(),
                    next.name(), percent));
        }
        return result;
    }

    /**
     * Advance the given books to their next phase (server-computed
     * per book) through the normal status-change path. Unknown ids
     * and books that are not eligible (phase not 100% done, deleted
     * or merged) are skipped. Returns the advanced books.
     */
    @Transactional
    public List<AdminBookRequestResponse> advanceRequests(AdvanceRequest dto) {
        if (dto.ids() == null || dto.ids().isEmpty()) {
            throw new BadRequestException("ids must not be empty.");
        }
        List<AdminBookRequestResponse> result = new ArrayList<>();
        for (Long id : dto.ids()) {
            var found = requestRepository.findById(id);
            if (found.isEmpty()) {
                continue;
            }
            BookRequest request = found.get();
            if (request.isDeleted() || request.getMergedIntoId() != null) {
                continue;
            }
            RequestStatus next = nextPhaseIfReady(request);
            if (next == null) {
                continue;
            }
            result.add(applyStatusChange(request, next));
        }
        return result;
    }

    /**
     * Merge duplicate open requests for the same book into one primary.
     * Secondaries keep their own requester/email but leave the work
     * queue; when the primary is completed they complete automatically
     * with the same book link (see propagateCompletionToMerged).
     * Returns the primary followed by the merged secondaries.
     */
    @Transactional
    public List<AdminBookRequestResponse> mergeRequests(MergeRequestsRequest dto) {
        if (dto.primaryId() == null || dto.mergedIds() == null || dto.mergedIds().isEmpty()) {
            throw new BadRequestException("primaryId and at least one mergedId are required.");
        }
        BookRequest primary = getRequest(dto.primaryId());
        if (primary.isDeleted()) {
            throw new BadRequestException("A deleted request cannot be the merge primary.");
        }
        if (primary.getMergedIntoId() != null) {
            throw new BadRequestException(
                    "The primary request is itself merged into another request.");
        }
        if (!OPEN_STATUSES.contains(primary.getStatus())) {
            throw new BadRequestException(
                    "Only open requests (New, In Progress, OCR, Translation, PDF Generation) can be merged.");
        }
        List<BookRequest> secondaries = new ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (Long mergedId : dto.mergedIds()) {
            if (mergedId == null || mergedId.equals(dto.primaryId()) || !seen.add(mergedId)) {
                continue;
            }
            BookRequest secondary = getRequest(mergedId);
            if (secondary.isDeleted()) {
                throw new BadRequestException(
                        "Request " + mergedId + " is deleted and cannot be merged.");
            }
            if (!OPEN_STATUSES.contains(secondary.getStatus())) {
                throw new BadRequestException(
                        "Only open requests (New, In Progress, OCR, Translation, PDF Generation) can be merged.");
            }
            if (!titlesSimilar(primary.getBookTitle(), secondary.getBookTitle())) {
                throw new BadRequestException(
                        "\"" + secondary.getBookTitle() + "\" does not match the primary book \""
                                + primary.getBookTitle() + "\". Only requests for the same book "
                                + "can be merged.");
            }
            if (secondary.getMergedIntoId() != null
                    && !secondary.getMergedIntoId().equals(dto.primaryId())) {
                throw new BadRequestException(
                        "\"" + secondary.getBookTitle() + "\" is already merged into another request.");
            }
            secondaries.add(secondary);
        }
        if (secondaries.isEmpty()) {
            throw new BadRequestException("No requests to merge into the primary.");
        }
        List<AdminBookRequestResponse> result = new ArrayList<>();
        result.add(toAdminResponse(primary));
        for (BookRequest secondary : secondaries) {
            if (!dto.primaryId().equals(secondary.getMergedIntoId())) {
                secondary.setMergedIntoId(dto.primaryId());
                BookRequest saved = requestRepository.save(secondary);
                logEvent(saved, "EDITED",
                        "Merged into \"" + primary.getBookTitle() + "\"");
                result.add(toAdminResponse(saved));
            } else {
                result.add(toAdminResponse(secondary));
            }
        }
        return result;
    }

    /**
     * When a primary request is completed, complete every request that
     * was merged into it: same book link and generated book name, the
     * secondary's own requested pages (or the primary's delivered count
     * when the secondary never stated a page count), a history event
     * and the usual completion email to its requester.
     */
    private void propagateCompletionToMerged(BookRequest primary) {
        List<BookRequest> secondaries = requestRepository.findByMergedIntoId(primary.getId());
        if (secondaries == null) {
            return;
        }
        for (BookRequest secondary : secondaries) {
            if (secondary.isDeleted() || secondary.getStatus() == RequestStatus.COMPLETED) {
                continue;
            }
            RequestStatus oldStatus = secondary.getStatus();
            secondary.setStatus(RequestStatus.COMPLETED);
            secondary.setCompletedDate(LocalDateTime.now());
            secondary.setBookLink(primary.getBookLink());
            secondary.setGeneratedBookName(primary.getGeneratedBookName());
            secondary.setPagesDelivered(secondary.getPagesRequested() != null
                    ? secondary.getPagesRequested()
                    : primary.getPagesDelivered());
            secondary.setPagesOcr(secondary.getPagesRequested() != null
                    ? secondary.getPagesRequested()
                    : primary.getPagesOcr());
            secondary.setPagesTranslated(secondary.getPagesRequested() != null
                    ? secondary.getPagesRequested()
                    : primary.getPagesTranslated());
            BookRequest saved = requestRepository.save(secondary);
            logEvent(saved, "STATUS_CHANGED",
                    "Status: " + label(oldStatus) + " → Completed (merged into \""
                            + primary.getBookTitle() + "\")");
            emailService.sendCompletionEmail(saved);
        }
    }

    @Transactional
    public AdminBookRequestResponse updatePriority(Long id, boolean priority) {
        BookRequest request = getRequest(id);
        boolean old = request.isPriority();
        request.setPriority(priority);
        BookRequest saved = requestRepository.save(request);
        if (old != priority) {
            logEvent(saved, "PRIORITY_CHANGED",
                    "Priority: " + (old ? "Yes" : "No") + " → " + (priority ? "Yes" : "No"));
        }
        return toAdminResponse(saved);
    }

    /** Admin deletes a request (e.g. a duplicate entry). */
    @Transactional
    public void deleteRequest(Long id) {
        BookRequest request = getRequest(id);
        request.setDeleted(true);
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "DELETED", "Request moved to recycle bin by admin");
    }

    /** Recycle bin: soft-deleted requests, most recently deleted first. */
    @Transactional(readOnly = true)
    public List<AdminBookRequestResponse> deletedRequests() {
        return toAdminResponses(requestRepository.findByDeletedTrueOrderByUpdatedAtDesc());
    }

    /** Restore a soft-deleted request from the recycle bin. */
    @Transactional
    public AdminBookRequestResponse restoreRequest(Long id) {
        BookRequest request = getRequest(id);
        request.setDeleted(false);
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "RESTORED", "Request restored from recycle bin by admin");
        return toAdminResponse(saved);
    }

    /** Activity history of one request, newest first. */
    @Transactional(readOnly = true)
    public List<RequestEventResponse> history(Long id) {
        getRequest(id); // 404 if the request does not exist
        return eventRepository.findByRequestIdOrderByCreatedAtDesc(id).stream()
                .map(RequestEventResponse::from)
                .toList();
    }

    /**
     * Global activity feed for the admin: the newest events across all
     * requests, with each request's current book title joined in batch.
     */
    @Transactional(readOnly = true)
    public List<ActivityEventResponse> activityFeed(int limit) {
        int capped = Math.max(1, Math.min(limit, 500));
        List<RequestEvent> events =
                eventRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, capped));
        if (events.isEmpty()) {
            return List.of();
        }
        List<Long> requestIds = events.stream()
                .map(RequestEvent::getRequestId)
                .distinct()
                .toList();
        Map<Long, String> titles = requestRepository.findAllById(requestIds).stream()
                .collect(Collectors.toMap(BookRequest::getId, BookRequest::getBookTitle));
        return events.stream()
                .map(e -> ActivityEventResponse.from(e, titles.get(e.getRequestId())))
                .toList();
    }

    /** Add an admin note to a request (visible to the requesting user). */
    @Transactional
    public NoteResponse addNote(Long id, String authorName, String text) {
        BookRequest request = getRequest(id);
        RequestNote saved = noteRepository.save(
                new RequestNote(request.getId(), "ADMIN", authorName, text.trim()));
        logEvent(request, "NOTE_ADDED", "Note added: " + preview(text));
        emailService.sendNoteEmail(request, text.trim());
        return NoteResponse.from(saved);
    }

    /** Notes on one request, newest first (admin view). */
    @Transactional(readOnly = true)
    public List<NoteResponse> notes(Long id) {
        getRequest(id);
        return noteRepository.findByRequestIdOrderByCreatedAtDesc(id).stream()
                .map(NoteResponse::from)
                .toList();
    }

    /** Notes on the caller's own request, newest first. */
    @Transactional(readOnly = true)
    public List<NoteResponse> myNotes(AppUser user, Long id) {
        BookRequest request = getRequest(id);
        if (!request.getUser().getId().equals(user.getId())) {
            throw new NotFoundException("Request not found.");
        }
        return noteRepository.findByRequestIdOrderByCreatedAtDesc(id).stream()
                .map(NoteResponse::from)
                .toList();
    }

    /**
     * The requesting user replies in the notes thread of their own
     * request. All admin users are emailed about the reply.
     */
    @Transactional
    public NoteResponse addMyNote(AppUser user, Long id, String text) {
        BookRequest request = getRequest(id);
        if (!request.getUser().getId().equals(user.getId())) {
            throw new NotFoundException("Request not found.");
        }
        RequestNote saved = noteRepository.save(new RequestNote(
                request.getId(), "USER", user.getDisplayName(), text.trim()));
        logEvent(request, "NOTE_ADDED",
                "Note added by " + user.getDisplayName() + ": " + preview(text));
        notificationService.notify(NotificationService.NOTE_REPLY,
                user.getDisplayName() + " replied on \"" + request.getBookTitle()
                        + "\": \"" + preview(text) + "\"",
                request.getId(), request.getBookTitle(), user.getDisplayName());
        String subject = "Pustakala Nestalu: reply on \"" + request.getBookTitle() + "\"";
        String body = "Namaste,\n\n"
                + user.getDisplayName() + " replied on the book request \""
                + request.getBookTitle() + "\":\n\n"
                + "\"" + text.trim() + "\"\n\n"
                + "You can see it on the Pustakala Nestalu website under "
                + "\"All Requests\" → \"Notes\".\n\n"
                + "— Pustakala Nestalu\n";
        for (AppUser admin : userRepository.findByRole(Role.ADMIN)) {
            if (admin.getEmail() != null && !admin.getEmail().isBlank()) {
                emailService.sendEmail(admin.getEmail(), subject, body);
            }
        }
        return NoteResponse.from(saved);
    }

    /** Edit the caller's own request — only while it is still New. */
    @Transactional
    public BookRequestResponse updateMyRequest(AppUser user, Long id,
                                               CreateBookRequestRequest dto) {
        BookRequest request = getRequest(id);
        if (!request.getUser().getId().equals(user.getId()) || request.isDeleted()) {
            throw new NotFoundException("Request not found.");
        }
        if (request.getStatus() != RequestStatus.NEW) {
            throw new BadRequestException(
                    "Only New requests can be edited. Please contact the admin for changes.");
        }
        if (dto.pagesRequested() != null && dto.pagesRequested() < 0) {
            throw new BadRequestException("pagesRequested cannot be negative.");
        }
        checkDuplicate(user.getId(), dto.bookTitle(), dto.force(), id);
        request.setPersonName(dto.personName().trim());
        request.setEmail(dto.email().trim());
        request.setBookTitle(dto.bookTitle().trim());
        request.setPagesRequested(dto.pagesRequested());
        request.setBookLink(dto.bookLink() == null || dto.bookLink().isBlank()
                ? null : dto.bookLink().trim());
        request.setNotes(dto.notes() == null || dto.notes().isBlank()
                ? null : dto.notes().trim());
        request.setLanguage(dto.language() == null || dto.language().isBlank()
                ? null : dto.language().trim());
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "EDITED", "Details edited by user");
        notificationService.notify(NotificationService.REQUEST_EDITED,
                user.getDisplayName() + " edited their request for \""
                        + saved.getBookTitle() + "\"",
                saved.getId(), saved.getBookTitle(), user.getDisplayName());
        return toResponse(saved);
    }

    /** Cancel (soft-delete) the caller's own request — only while New. */
    @Transactional
    public void cancelMyRequest(AppUser user, Long id) {
        BookRequest request = getRequest(id);
        if (!request.getUser().getId().equals(user.getId()) || request.isDeleted()) {
            throw new NotFoundException("Request not found.");
        }
        if (request.getStatus() != RequestStatus.NEW) {
            throw new BadRequestException(
                    "Only New requests can be cancelled. Please contact the admin.");
        }
        request.setDeleted(true);
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "DELETED", "Request cancelled by user");
        notificationService.notify(NotificationService.REQUEST_CANCELLED,
                user.getDisplayName() + " cancelled their request for \""
                        + saved.getBookTitle() + "\"",
                saved.getId(), saved.getBookTitle(), user.getDisplayName());
    }

    /** Recent meaningful updates across the caller's own requests. */
    @Transactional(readOnly = true)
    public List<UserUpdateResponse> myUpdates(AppUser user) {
        List<Long> ids = requestRepository.findByUserIdAndDeletedFalseOrderByCreatedAtDesc(user.getId())
                .stream().map(BookRequest::getId).toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        java.util.Set<String> meaningful = java.util.Set.of(
                "STATUS_CHANGED", "PAGES_UPDATED", "OCR_UPDATED", "TRANSLATION_UPDATED",
                "NOTE_ADDED", "PRIORITY_CHANGED");
        return eventRepository.findByRequestIdInOrderByCreatedAtDesc(ids).stream()
                .filter(e -> meaningful.contains(e.getEventType()))
                .limit(15)
                .map(UserUpdateResponse::from)
                .toList();
    }

    /** Overall counts for the user home summary (no personal details). */
    @Transactional(readOnly = true)
    public RequestSummaryResponse summary() {
        List<BookRequest> all = requestRepository.findAll().stream()
                .filter(r -> !r.isDeleted())
                .toList();
        long pagesRequested = all.stream()
                .mapToLong(r -> r.getPagesRequested() == null ? 0 : r.getPagesRequested()).sum();
        long pagesDelivered = completedPagesDelivered(all);
        return new RequestSummaryResponse(
                all.size(),
                countStatus(all, RequestStatus.NEW),
                countStatus(all, RequestStatus.IN_PROGRESS),
                countStatus(all, RequestStatus.OCR),
                countStatus(all, RequestStatus.COMPLETED),
                countStatus(all, RequestStatus.REJECTED),
                pagesRequested,
                pagesDelivered,
                countStatus(all, RequestStatus.TRANSLATION),
                countStatus(all, RequestStatus.PDF_GENERATION));
    }

    /**
     * Bulk update: applies the non-null fields (status, pagesDelivered,
     * addPages, pagesOcr, addOcrPages, pagesTranslated,
     * addTranslatedPages, priority, dueDate, category) to every listed
     * request. Unknown ids are skipped.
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
            RequestStatus oldStatus = request.getStatus();
            int oldPages = request.getPagesDelivered();
            int oldOcrPages = request.getPagesOcr();
            int oldTranslatedPages = request.getPagesTranslated();
            boolean oldPriority = request.isPriority();
            if (dto.status() != null) {
                if (dto.status() == RequestStatus.COMPLETED) {
                    if (!wasCompleted) {
                        request.setCompletedDate(LocalDateTime.now());
                    }
                    if (dto.pagesDelivered() == null && request.getPagesRequested() != null) {
                        request.setPagesDelivered(request.getPagesRequested());
                    }
                    if (dto.pagesOcr() == null && request.getPagesOcr() == 0
                            && request.getPagesRequested() != null) {
                        request.setPagesOcr(request.getPagesRequested());
                    }
                    if (dto.pagesTranslated() == null && request.getPagesTranslated() == 0
                            && request.getPagesRequested() != null) {
                        request.setPagesTranslated(request.getPagesRequested());
                    }
                } else {
                    request.setCompletedDate(null);
                }
                request.setStatus(dto.status());
            }
            if (dto.pagesDelivered() != null) {
                request.setPagesDelivered(dto.pagesDelivered());
            }
            if (dto.addPages() != null) {
                // Relative update (e.g. today's OCR batch); floored at 0.
                // The PAGES_UPDATED event below keeps the "old → new"
                // shape the progress sparkline parser relies on.
                request.setPagesDelivered(
                        Math.max(0, request.getPagesDelivered() + dto.addPages()));
            }
            if (dto.pagesOcr() != null) {
                request.setPagesOcr(dto.pagesOcr());
            }
            if (dto.addOcrPages() != null) {
                request.setPagesOcr(
                        Math.max(0, request.getPagesOcr() + dto.addOcrPages()));
            }
            if (dto.pagesTranslated() != null) {
                request.setPagesTranslated(dto.pagesTranslated());
            }
            if (dto.addTranslatedPages() != null) {
                request.setPagesTranslated(
                        Math.max(0, request.getPagesTranslated() + dto.addTranslatedPages()));
            }
            if (dto.priority() != null) {
                request.setPriority(dto.priority());
            }
            boolean dueChanged = dto.dueDate() != null
                    && !dto.dueDate().equals(request.getDueDate());
            if (dto.dueDate() != null) {
                request.setDueDate(dto.dueDate());
            }
            boolean categoryChanged = dto.category() != null
                    && !dto.category().trim().equals(
                            request.getCategory() == null ? "" : request.getCategory());
            if (dto.category() != null) {
                request.setCategory(dto.category().isBlank() ? null : dto.category().trim());
            }
            BookRequest saved = requestRepository.save(request);
            if (saved.getStatus() != oldStatus) {
                logEvent(saved, "STATUS_CHANGED",
                        "Bulk update — Status: " + label(oldStatus) + " → " + label(saved.getStatus()));
                if (saved.getStatus() != RequestStatus.COMPLETED) {
                    emailService.sendStatusEmail(saved, label(oldStatus), label(saved.getStatus()));
                }
            }
            if (saved.getPagesDelivered() != oldPages) {
                logEvent(saved, "PAGES_UPDATED",
                        "Bulk update — Pages delivered: " + oldPages + " → " + saved.getPagesDelivered());
            }
            if (saved.getPagesOcr() != oldOcrPages) {
                logEvent(saved, "OCR_UPDATED",
                        "Bulk update — Pages OCR'd: " + oldOcrPages + " → " + saved.getPagesOcr());
            }
            if (saved.getPagesTranslated() != oldTranslatedPages) {
                logEvent(saved, "TRANSLATION_UPDATED",
                        "Bulk update — Pages translated: " + oldTranslatedPages + " → "
                                + saved.getPagesTranslated());
            }
            if (saved.isPriority() != oldPriority) {
                logEvent(saved, "PRIORITY_CHANGED",
                        "Bulk update — Priority: " + (oldPriority ? "Yes" : "No") + " → "
                                + (saved.isPriority() ? "Yes" : "No"));
            }
            if (dueChanged) {
                logEvent(saved, "EDITED",
                        "Bulk update — Due date set to " + saved.getDueDate().toLocalDate());
            }
            if (categoryChanged) {
                logEvent(saved, "EDITED",
                        "Bulk update — Category: "
                                + (saved.getCategory() == null ? "(cleared)" : saved.getCategory()));
            }
            if (!wasCompleted && saved.getStatus() == RequestStatus.COMPLETED) {
                emailService.sendCompletionEmail(saved);
                propagateCompletionToMerged(saved);
            }
            updated.add(toAdminResponse(saved));
        }
        return updated;
    }

    @Transactional
    public AdminBookRequestResponse updatePagesDelivered(Long id, int pagesDelivered) {        BookRequest request = getRequest(id);
        if (pagesDelivered < 0) {
            throw new BadRequestException("pagesDelivered cannot be negative.");
        }
        int oldPages = request.getPagesDelivered();
        // No upper bound: delivered pages can exceed the requested estimate.
        request.setPagesDelivered(pagesDelivered);
        BookRequest saved = requestRepository.save(request);
        if (pagesDelivered != oldPages) {
            logEvent(saved, "PAGES_UPDATED",
                    "Pages delivered: " + oldPages + " → " + pagesDelivered);
        }
        return toAdminResponse(saved);
    }

    /** Admin sets the OCR'd page count (Update Progress popup). */
    @Transactional
    public AdminBookRequestResponse updatePagesOcr(Long id, int pagesOcr) {
        BookRequest request = getRequest(id);
        if (pagesOcr < 0) {
            throw new BadRequestException("pagesOcr cannot be negative.");
        }
        int oldPages = request.getPagesOcr();
        // No upper bound: OCR'd pages can exceed the requested estimate.
        request.setPagesOcr(pagesOcr);
        BookRequest saved = requestRepository.save(request);
        if (pagesOcr != oldPages) {
            logEvent(saved, "OCR_UPDATED",
                    "Pages OCR'd: " + oldPages + " → " + pagesOcr);
        }
        return toAdminResponse(saved);
    }

    /** Admin sets the translated page count (Update Progress popup). */
    @Transactional
    public AdminBookRequestResponse updatePagesTranslated(Long id, int pagesTranslated) {
        BookRequest request = getRequest(id);
        if (pagesTranslated < 0) {
            throw new BadRequestException("pagesTranslated cannot be negative.");
        }
        int oldPages = request.getPagesTranslated();
        // No upper bound: translated pages can exceed the requested estimate.
        request.setPagesTranslated(pagesTranslated);
        BookRequest saved = requestRepository.save(request);
        if (pagesTranslated != oldPages) {
            logEvent(saved, "TRANSLATION_UPDATED",
                    "Pages translated: " + oldPages + " → " + pagesTranslated);
        }
        return toAdminResponse(saved);
    }

    /**
     * Admin assigns (or clears, with null/blank) the generated book name —
     * the name of the output book/file produced for this request, so the
     * right generated book can be tracked and shared with the right user.
     */
    @Transactional
    public AdminBookRequestResponse updateGeneratedBookName(Long id, String generatedBookName) {
        BookRequest request = getRequest(id);
        String newName = generatedBookName == null || generatedBookName.isBlank()
                ? null : generatedBookName.trim();
        String oldName = request.getGeneratedBookName();
        request.setGeneratedBookName(newName);
        BookRequest saved = requestRepository.save(request);
        if (!java.util.Objects.equals(oldName, newName)) {
            logEvent(saved, "EDITED", newName == null
                    ? "Generated book name cleared"
                    : "Generated book name set to \"" + newName + "\"");
        }
        return toAdminResponse(saved);
    }

    /**
     * Admin sets (or clears, with null/blank) the book link — the URL of
     * the finished book, e.g. a PDF uploaded to Cloudinary from the
     * Update Progress popup.
     */
    @Transactional
    public AdminBookRequestResponse updateBookLink(Long id, String bookLink) {
        BookRequest request = getRequest(id);
        String newLink = bookLink == null || bookLink.isBlank()
                ? null : bookLink.trim();
        String oldLink = request.getBookLink();
        request.setBookLink(newLink);
        BookRequest saved = requestRepository.save(request);
        if (!java.util.Objects.equals(oldLink, newLink)) {
            logEvent(saved, "EDITED", newLink == null
                    ? "Book link cleared"
                    : "Book link set to \"" + newLink + "\"");
        }
        return toAdminResponse(saved);
    }

    /**
     * Validate an assignee id: the user must exist and be staff (ADMIN
     * or HELPER) — plain USERs cannot be assigned books. Returns the
     * user, or null when assigneeId is null (clearing).
     */
    private AppUser validateAssignee(Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        AppUser assignee = userRepository.findById(assigneeId)
                .orElseThrow(() -> new BadRequestException(
                        "Assignee user not found."));
        if (assignee.getRole() != Role.ADMIN && assignee.getRole() != Role.HELPER) {
            throw new BadRequestException(
                    "Books can only be assigned to an admin or helper user.");
        }
        return assignee;
    }

    /**
     * Assign a book to a staff member (ADMIN/HELPER) for scanning/OCR
     * work, or clear the assignment with null.
     */
    @Transactional
    public AdminBookRequestResponse assignRequest(Long id, Long assigneeId) {
        BookRequest request = getRequest(id);
        AppUser assignee = validateAssignee(assigneeId);
        Long oldAssigneeId = request.getAssigneeId();
        request.setAssigneeId(assigneeId);
        BookRequest saved = requestRepository.save(request);
        if (!java.util.Objects.equals(oldAssigneeId, assigneeId)) {
            logEvent(saved, "EDITED", assignee == null
                    ? "Assignment cleared"
                    : "Assigned to " + assignee.getDisplayName());
        }
        return toAdminResponse(saved);
    }

    /**
     * Resolve the target owner of a reassignment: the user must exist
     * (any role — books normally belong to plain USERs, but an admin
     * may also hold requests of their own).
     */
    private AppUser validateTargetOwner(Long userId) {
        if (userId == null) {
            throw new BadRequestException("userId is required.");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new BadRequestException(
                        "Target user not found."));
    }

    /** Move one book to a new owner, save it and log the change. The
     *  denormalized personName/email contact fields are left as they
     *  are — only ownership (whose "My Requests" list it is) moves. */
    private BookRequest moveToOwner(BookRequest request, AppUser newOwner) {
        AppUser oldOwner = request.getUser();
        request.setUser(newOwner);
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "REASSIGNED", "Reassigned from "
                + (oldOwner == null ? "?" : oldOwner.getDisplayName())
                + " to " + newOwner.getDisplayName());
        return saved;
    }

    /**
     * Reassign one book to a different owner. Books are often loaded
     * by the admin under a placeholder user because the real user's
     * account does not exist yet; once it is created the book moves
     * over. Any status is allowed, including COMPLETED books and
     * merged secondaries (mergedIntoId is left as-is). Reassigning
     * to the current owner is rejected.
     */
    @Transactional
    public AdminBookRequestResponse reassignRequest(Long id, Long userId) {
        BookRequest request = getRequest(id);
        AppUser newOwner = validateTargetOwner(userId);
        if (request.getUser() != null
                && userId.equals(request.getUser().getId())) {
            throw new BadRequestException(
                    "This book already belongs to " + newOwner.getDisplayName() + ".");
        }
        return toAdminResponse(moveToOwner(request, newOwner));
    }

    /**
     * Reassign many books to one owner. Unknown ids and books already
     * owned by the target user are skipped and counted.
     */
    @Transactional
    public ReassignResultResponse bulkReassign(BulkReassignRequest dto) {
        if (dto.ids() == null || dto.ids().isEmpty()) {
            throw new BadRequestException("ids must not be empty.");
        }
        AppUser newOwner = validateTargetOwner(dto.userId());
        int moved = 0;
        int skipped = 0;
        for (Long id : dto.ids()) {
            if (id == null) {
                skipped++;
                continue;
            }
            var found = requestRepository.findById(id);
            if (found.isEmpty()) {
                skipped++;
                continue;
            }
            BookRequest request = found.get();
            if (request.getUser() != null
                    && dto.userId().equals(request.getUser().getId())) {
                skipped++;
                continue;
            }
            moveToOwner(request, newOwner);
            moved++;
        }
        return new ReassignResultResponse(moved, skipped);
    }

    /**
     * Move every non-deleted book of one user to another user — the
     * placeholder-cleanup path. Books in the recycle bin (deleted)
     * stay with the source user.
     */
    @Transactional
    public ReassignResultResponse reassignAll(ReassignAllRequest dto) {
        if (dto.fromUserId() == null || dto.toUserId() == null) {
            throw new BadRequestException("fromUserId and toUserId are required.");
        }
        if (dto.fromUserId().equals(dto.toUserId())) {
            throw new BadRequestException(
                    "Books cannot be transferred to the same user.");
        }
        AppUser from = userRepository.findById(dto.fromUserId())
                .orElseThrow(() -> new BadRequestException(
                        "Source user not found."));
        AppUser to = validateTargetOwner(dto.toUserId());
        List<BookRequest> books = requestRepository
                .findByUserIdAndDeletedFalseOrderByCreatedAtDesc(from.getId());
        int moved = 0;
        if (books != null) {
            for (BookRequest book : books) {
                moveToOwner(book, to);
                moved++;
            }
        }
        return new ReassignResultResponse(moved, 0);
    }

    /** Staff members (ADMIN + HELPER) for the assignee dropdown. */
    @Transactional(readOnly = true)
    public List<StaffResponse> listStaff() {
        List<AppUser> staff = new ArrayList<>();
        staff.addAll(userRepository.findByRole(Role.ADMIN));
        staff.addAll(userRepository.findByRole(Role.HELPER));
        return staff.stream()
                .sorted(java.util.Comparator.comparing(
                        AppUser::getDisplayName,
                        java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .map(StaffResponse::from)
                .toList();
    }

    /**
     * Attach a file/link to a book (e.g. "Part 1" of a large book, or a
     * PDF uploaded to Cloudinary). Label defaults to "File".
     */
    @Transactional
    public BookFileResponse addBookFile(Long id, CreateBookFileRequest dto) {
        BookRequest request = getRequest(id);
        if (dto.url() == null || dto.url().isBlank()) {
            throw new BadRequestException("url is required.");
        }
        String label = dto.label() == null || dto.label().isBlank()
                ? "File" : dto.label().trim();
        BookFile saved = fileRepository.save(
                new BookFile(request.getId(), label, dto.url().trim()));
        logEvent(request, "EDITED", "Book file added: " + label);
        return BookFileResponse.from(saved);
    }

    /** Remove a file/link from a book. */
    @Transactional
    public void deleteBookFile(Long id, Long fileId) {
        BookRequest request = getRequest(id);
        BookFile file = fileRepository.findById(fileId)
                .orElseThrow(() -> new NotFoundException("Book file not found."));
        if (!request.getId().equals(file.getRequestId())) {
            throw new NotFoundException("Book file not found.");
        }
        fileRepository.delete(file);
        logEvent(request, "EDITED", "Book file removed: " + file.getLabel());
    }

    /**
     * Search inside notes: distinct ids of requests having at least one
     * note whose text contains the query (case-insensitive). A blank
     * query matches nothing.
     */
    @Transactional(readOnly = true)
    public List<Long> searchNotes(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        List<RequestNote> matches =
                noteRepository.findByTextContainingIgnoreCase(query.trim());
        if (matches == null) {
            return List.of();
        }
        return matches.stream()
                .map(RequestNote::getRequestId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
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
        boolean duplicate = requestRepository
                .findByUserIdAndBookTitleIgnoreCase(user.getId(), bookTitle.trim()).stream()
                .anyMatch(r -> !r.isDeleted() && r.getStatus() != RequestStatus.REJECTED);
        if (duplicate) {
            throw new BadRequestException(
                    "Duplicate: '" + bookTitle.trim() + "' already exists for this user.");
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
        Integer pagesOcr = parseInt(value(row, columns, "pagesocr"), "pagesOcr");
        int ocrPages = pagesOcr == null ? 0 : pagesOcr;
        if (ocrPages < 0) {
            throw new BadRequestException("pagesOcr cannot be negative.");
        }
        Integer pagesTranslated = parseInt(value(row, columns, "pagestranslated"), "pagesTranslated");
        int translatedPages = pagesTranslated == null ? 0 : pagesTranslated;
        if (translatedPages < 0) {
            throw new BadRequestException("pagesTranslated cannot be negative.");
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
        request.setPagesOcr(ocrPages);
        request.setPagesTranslated(translatedPages);
        request.setStatus(status);
        if (status == RequestStatus.COMPLETED) {
            if (delivered == 0 && pagesRequested != null) {
                request.setPagesDelivered(pagesRequested);
            }
            if (ocrPages == 0 && pagesRequested != null) {
                request.setPagesOcr(pagesRequested);
            }
            if (translatedPages == 0 && pagesRequested != null) {
                request.setPagesTranslated(pagesRequested);
            }
            LocalDate completedDate = parseDate(value(row, columns, "completeddate"));
            request.setCompletedDate(completedDate != null
                    ? completedDate.atStartOfDay()
                    : request.getRequestDate());
        }
        LocalDate dueDate = parseDate(value(row, columns, "duedate"));
        if (dueDate != null) {
            request.setDueDate(dueDate.atStartOfDay());
        }
        String coverImageUrl = value(row, columns, "coverimageurl");
        if (coverImageUrl != null && !coverImageUrl.isBlank()) {
            request.setCoverImageUrl(coverImageUrl.trim());
        }
        String category = value(row, columns, "category");
        if (category != null && !category.isBlank()) {
            request.setCategory(category.trim());
        }
        String language = value(row, columns, "language");
        if (language != null && !language.isBlank()) {
            request.setLanguage(language.trim());
        }
        String generatedBookName = value(row, columns, "generatedbookname");
        if (generatedBookName != null && !generatedBookName.isBlank()) {
            request.setGeneratedBookName(generatedBookName.trim());
        }
        BookRequest saved = requestRepository.save(request);
        logEvent(saved, "CREATED", "Request imported from CSV for " + user.getDisplayName());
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
                    + "' is not valid (use NEW, IN_PROGRESS, OCR, TRANSLATION, "
                    + "PDF_GENERATION, REJECTED or COMPLETED).");
        }
    }

    private BookRequest getRequest(Long id) {
        return requestRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Book request not found."));
    }
}
