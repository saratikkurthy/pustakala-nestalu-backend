package com.sarat.bookrequest.controller;

import com.sarat.bookrequest.dto.BookRequestResponse;
import com.sarat.bookrequest.dto.CreateBookRequestRequest;
import com.sarat.bookrequest.dto.CreateNoteRequest;
import com.sarat.bookrequest.dto.NoteResponse;
import com.sarat.bookrequest.dto.RequestSummaryResponse;
import com.sarat.bookrequest.dto.UserUpdateResponse;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.service.AuthService;
import com.sarat.bookrequest.service.BookRequestService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Book requests for the logged-in user (any role). */
@RestController
@RequestMapping("/api/requests")
public class BookRequestController {

    private final BookRequestService requestService;
    private final AuthService authService;

    public BookRequestController(BookRequestService requestService, AuthService authService) {
        this.requestService = requestService;
        this.authService = authService;
    }

    @PostMapping
    public ResponseEntity<BookRequestResponse> createRequest(
            Authentication authentication,
            @Valid @RequestBody CreateBookRequestRequest request) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requestService.createRequest(user, request));
    }

    /** Only the caller's own requests, newest first. */
    @GetMapping("/mine")
    public ResponseEntity<List<BookRequestResponse>> myRequests(Authentication authentication) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.ok(requestService.myRequests(user));
    }

    /** Overall request counts (summary only, no other users' details). */
    @GetMapping("/summary")
    public ResponseEntity<RequestSummaryResponse> summary() {
        return ResponseEntity.ok(requestService.summary());
    }

    /** Notes on the caller's own request (admin notes + own replies). */
    @GetMapping("/{id}/notes")
    public ResponseEntity<List<NoteResponse>> myNotes(Authentication authentication,
                                                      @PathVariable Long id) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.ok(requestService.myNotes(user, id));
    }

    /** Reply in the notes thread of the caller's own request. */
    @PostMapping("/{id}/notes")
    public ResponseEntity<NoteResponse> addMyNote(Authentication authentication,
                                                  @PathVariable Long id,
                                                  @Valid @RequestBody CreateNoteRequest request) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requestService.addMyNote(user, id, request.text()));
    }

    /** Edit the caller's own request (New requests only). */
    @PutMapping("/{id}")
    public ResponseEntity<BookRequestResponse> updateMyRequest(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody CreateBookRequestRequest request) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.ok(requestService.updateMyRequest(user, id, request));
    }

    /** Cancel the caller's own request (New requests only). */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancelMyRequest(Authentication authentication,
                                                @PathVariable Long id) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        requestService.cancelMyRequest(user, id);
        return ResponseEntity.noContent().build();
    }

    /** Recent updates across the caller's own requests. */
    @GetMapping("/updates")
    public ResponseEntity<List<UserUpdateResponse>> myUpdates(Authentication authentication) {
        AppUser user = authService.getUserByLoginId(authentication.getName());
        return ResponseEntity.ok(requestService.myUpdates(user));
    }
}
