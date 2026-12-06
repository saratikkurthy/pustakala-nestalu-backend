package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.AdminBookRequestResponse;
import com.sarat.bookrequest.dto.AdminCreateBookRequestRequest;
import com.sarat.bookrequest.dto.AdvanceRequest;
import com.sarat.bookrequest.dto.AdvanceSuggestionResponse;
import com.sarat.bookrequest.dto.AssignRequest;
import com.sarat.bookrequest.dto.BatchCompleteRequest;
import com.sarat.bookrequest.dto.BookFileResponse;
import com.sarat.bookrequest.dto.BookLinkRequest;
import com.sarat.bookrequest.dto.BulkReassignRequest;
import com.sarat.bookrequest.dto.BulkUpdateRequest;
import com.sarat.bookrequest.dto.CompletedDateRequest;
import com.sarat.bookrequest.dto.CreateBookFileRequest;
import com.sarat.bookrequest.dto.CreateNoteRequest;
import com.sarat.bookrequest.dto.GeneratedBookNameRequest;
import com.sarat.bookrequest.dto.ImportResultResponse;
import com.sarat.bookrequest.dto.MergeRequestsRequest;
import com.sarat.bookrequest.dto.MergeSuggestionResponse;
import com.sarat.bookrequest.dto.NoteResponse;
import com.sarat.bookrequest.dto.NoteSearchResponse;
import com.sarat.bookrequest.dto.PagesDeliveredRequest;
import com.sarat.bookrequest.dto.PagesOcrRequest;
import com.sarat.bookrequest.dto.PagesTranslatedRequest;
import com.sarat.bookrequest.dto.PriorityRequest;
import com.sarat.bookrequest.dto.ReassignAllRequest;
import com.sarat.bookrequest.dto.ReassignRequest;
import com.sarat.bookrequest.dto.ReassignResultResponse;
import com.sarat.bookrequest.dto.RequestEventResponse;
import com.sarat.bookrequest.dto.ReuseCompletedRequest;
import com.sarat.bookrequest.dto.StatusRequest;
import com.sarat.bookrequest.dto.UpdateBookRequestRequest;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.service.AuthService;
import com.sarat.bookrequest.service.BookRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Admin-only request queue (enforced by SecurityConfig: /api/admin/**). */
@RestController
@RequestMapping("/api/admin/requests")
public class AdminRequestController {

    private final BookRequestService requestService;
    private final AuthService authService;

    public AdminRequestController(BookRequestService requestService, AuthService authService) {
        this.requestService = requestService;
        this.authService = authService;
    }

    /** All requests, oldest first (work queue order). */
    @GetMapping
    public ResponseEntity<List<AdminBookRequestResponse>> allRequests() {
        return ResponseEntity.ok(requestService.allRequests());
    }

    /** Create a request on behalf of a user (initial setup / backfill). */
    @PostMapping
    public ResponseEntity<AdminBookRequestResponse> adminCreateRequest(
            @Valid @RequestBody AdminCreateBookRequestRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requestService.adminCreateRequest(request));
    }

    /** Bulk-import requests from CSV text (header row required). */
    @PostMapping(value = "/import", consumes = {"text/csv", "text/plain"})
    public ResponseEntity<ImportResultResponse> importRequests(@RequestBody String csv) {
        return ResponseEntity.ok(requestService.importRequests(csv));
    }

    /** Edit an existing request (full update of editable fields). */
    @PutMapping("/{id}")
    public ResponseEntity<AdminBookRequestResponse> updateRequest(
            @PathVariable Long id, @Valid @RequestBody UpdateBookRequestRequest request) {
        return ResponseEntity.ok(requestService.updateRequest(id, request));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<AdminBookRequestResponse> updateStatus(
            @PathVariable Long id, @Valid @RequestBody StatusRequest request) {
        return ResponseEntity.ok(requestService.updateStatus(id, request.status()));
    }

    @PatchMapping("/{id}/pages-delivered")
    public ResponseEntity<AdminBookRequestResponse> updatePagesDelivered(
            @PathVariable Long id, @Valid @RequestBody PagesDeliveredRequest request) {
        return ResponseEntity.ok(requestService.updatePagesDelivered(id, request.pagesDelivered()));
    }

    @PatchMapping("/{id}/pages-ocr")
    public ResponseEntity<AdminBookRequestResponse> updatePagesOcr(
            @PathVariable Long id, @Valid @RequestBody PagesOcrRequest request) {
        return ResponseEntity.ok(requestService.updatePagesOcr(id, request.pagesOcr()));
    }

    @PatchMapping("/{id}/pages-translated")
    public ResponseEntity<AdminBookRequestResponse> updatePagesTranslated(
            @PathVariable Long id, @Valid @RequestBody PagesTranslatedRequest request) {
        return ResponseEntity.ok(
                requestService.updatePagesTranslated(id, request.pagesTranslated()));
    }

    @PatchMapping("/{id}/completed-date")
    public ResponseEntity<AdminBookRequestResponse> updateCompletedDate(
            @PathVariable Long id, @RequestBody CompletedDateRequest request) {
        return ResponseEntity.ok(requestService.updateCompletedDate(id, request.completedDate()));
    }

    @PatchMapping("/{id}/priority")
    public ResponseEntity<AdminBookRequestResponse> updatePriority(
            @PathVariable Long id, @Valid @RequestBody PriorityRequest request) {
        return ResponseEntity.ok(requestService.updatePriority(id, request.priority()));
    }

    /** Set (or clear) the generated book name of a request. */
    @PatchMapping("/{id}/generated-book-name")
    public ResponseEntity<AdminBookRequestResponse> updateGeneratedBookName(
            @PathVariable Long id, @Valid @RequestBody GeneratedBookNameRequest request) {
        return ResponseEntity.ok(
                requestService.updateGeneratedBookName(id, request.generatedBookName()));
    }

    @PatchMapping("/{id}/book-link")
    public ResponseEntity<AdminBookRequestResponse> updateBookLink(
            @PathVariable Long id, @Valid @RequestBody BookLinkRequest request) {
        return ResponseEntity.ok(
                requestService.updateBookLink(id, request.bookLink()));
    }

    /** Assign a book to a staff member (ADMIN/HELPER), or clear with null. */
    @PatchMapping("/{id}/assign")
    public ResponseEntity<AdminBookRequestResponse> assignRequest(
            @PathVariable Long id, @RequestBody AssignRequest request) {
        return ResponseEntity.ok(
                requestService.assignRequest(id, request.assigneeId()));
    }

    /**
     * Reassign one book to a different owner (ADMIN-only — see
     * SecurityConfig). For books loaded under a placeholder user
     * before the real user's account existed.
     */
    @PatchMapping("/{id}/reassign")
    public ResponseEntity<AdminBookRequestResponse> reassignRequest(
            @PathVariable Long id, @Valid @RequestBody ReassignRequest request) {
        return ResponseEntity.ok(
                requestService.reassignRequest(id, request.userId()));
    }

    /**
     * Reassign many books to one owner (ADMIN-only). Unknown ids and
     * books already owned by the target user are skipped.
     */
    @PostMapping("/bulk-reassign")
    public ResponseEntity<ReassignResultResponse> bulkReassign(
            @Valid @RequestBody BulkReassignRequest request) {
        return ResponseEntity.ok(requestService.bulkReassign(request));
    }

    /**
     * Move every non-deleted book of one user to another user
     * (ADMIN-only) — the placeholder-cleanup path.
     */
    @PostMapping("/reassign-all")
    public ResponseEntity<ReassignResultResponse> reassignAll(
            @Valid @RequestBody ReassignAllRequest request) {
        return ResponseEntity.ok(requestService.reassignAll(request));
    }

    /** Attach a file/link to a book (e.g. Part 1 / Part 2 of a large book). */
    @PostMapping("/{id}/files")
    public ResponseEntity<BookFileResponse> addBookFile(
            @PathVariable Long id, @Valid @RequestBody CreateBookFileRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requestService.addBookFile(id, request));
    }

    /** Remove a file/link from a book. */
    @DeleteMapping("/{id}/files/{fileId}")
    public ResponseEntity<Void> deleteBookFile(
            @PathVariable Long id, @PathVariable Long fileId) {
        requestService.deleteBookFile(id, fileId);
        return ResponseEntity.noContent().build();
    }

    /** Search inside notes: ids of requests whose notes contain the text. */
    @GetMapping("/search-notes")
    public ResponseEntity<NoteSearchResponse> searchNotes(
            @RequestParam(name = "q", required = false) String query) {
        return ResponseEntity.ok(
                new NoteSearchResponse(requestService.searchNotes(query)));
    }

    /** Bulk update: set status / pages delivered / priority on many requests. */
    @PostMapping("/bulk")
    public ResponseEntity<List<AdminBookRequestResponse>> bulkUpdate(
            @Valid @RequestBody BulkUpdateRequest request) {
        return ResponseEntity.ok(requestService.bulkUpdate(request));
    }

    /**
     * Complete many books at once with one shared book link and/or
     * generated book name. Already-completed books are skipped.
     */
    @PostMapping("/batch-complete")
    public ResponseEntity<List<AdminBookRequestResponse>> batchComplete(
            @Valid @RequestBody BatchCompleteRequest request) {
        return ResponseEntity.ok(requestService.batchComplete(request));
    }

    /**
     * Merge duplicate open requests for the same book into one primary.
     * Secondaries complete automatically when the primary completes.
     */
    @PostMapping("/merge")
    public ResponseEntity<List<AdminBookRequestResponse>> mergeRequests(
            @Valid @RequestBody MergeRequestsRequest request) {
        return ResponseEntity.ok(requestService.mergeRequests(request));
    }

    /** Suggested duplicate groups among open requests (fuzzy title match). */
    @GetMapping("/merge-suggestions")
    public ResponseEntity<List<MergeSuggestionResponse>> mergeSuggestions() {
        return ResponseEntity.ok(requestService.mergeSuggestions());
    }

    /**
     * Complete an open request by reusing an already-completed book
     * for the same title: copies its link, generated book name and
     * files, then completes through the normal path (email included).
     */
    @PostMapping("/{id}/reuse-completed")
    public ResponseEntity<AdminBookRequestResponse> reuseCompleted(
            @PathVariable Long id, @Valid @RequestBody ReuseCompletedRequest request) {
        return ResponseEntity.ok(
                requestService.reuseCompleted(id, request.sourceId()));
    }

    /** Books whose current phase is 100% done, ready to advance. */
    @GetMapping("/advance-suggestions")
    public ResponseEntity<List<AdvanceSuggestionResponse>> advanceSuggestions() {
        return ResponseEntity.ok(requestService.advanceSuggestions());
    }

    /**
     * Advance books to their next phase (OCR → Translation,
     * Translation → PDF Generation). The server computes each book's
     * target phase; ineligible books and unknown ids are skipped.
     */
    @PostMapping("/advance")
    public ResponseEntity<List<AdminBookRequestResponse>> advanceRequests(
            @Valid @RequestBody AdvanceRequest request) {
        return ResponseEntity.ok(requestService.advanceRequests(request));
    }

    /** Delete a request (e.g. a duplicate entry) — soft delete to recycle bin. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRequest(@PathVariable Long id) {
        requestService.deleteRequest(id);
        return ResponseEntity.noContent().build();
    }

    /** Recycle bin: soft-deleted requests. */
    @GetMapping("/deleted")
    public ResponseEntity<List<AdminBookRequestResponse>> deletedRequests() {
        return ResponseEntity.ok(requestService.deletedRequests());
    }

    /** Restore a soft-deleted request. */
    @PostMapping("/{id}/restore")
    public ResponseEntity<AdminBookRequestResponse> restoreRequest(@PathVariable Long id) {
        return ResponseEntity.ok(requestService.restoreRequest(id));
    }

    /** Activity history of one request, newest first. */
    @GetMapping("/{id}/history")
    public ResponseEntity<List<RequestEventResponse>> history(@PathVariable Long id) {
        return ResponseEntity.ok(requestService.history(id));
    }

    /** Notes on one request, newest first. */
    @GetMapping("/{id}/notes")
    public ResponseEntity<List<NoteResponse>> notes(@PathVariable Long id) {
        return ResponseEntity.ok(requestService.notes(id));
    }

    /** Add a note to a request (visible to the requesting user). */
    @PostMapping("/{id}/notes")
    public ResponseEntity<NoteResponse> addNote(@PathVariable Long id,
                                                Authentication authentication,
                                                @Valid @RequestBody CreateNoteRequest request) {
        AppUser admin = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requestService.addNote(id, admin.getDisplayName(), request.text()));
    }
}
