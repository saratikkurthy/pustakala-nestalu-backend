package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.BookRequest;

import java.time.LocalDateTime;
import java.util.List;

/** Admin view of a book request — includes who requested it. */
public record AdminBookRequestResponse(
        Long id,
        Long userId,
        String requesterLoginId,
        String requesterDisplayName,
        String requesterEmail,
        String personName,
        String email,
        String bookTitle,
        LocalDateTime requestDate,
        Integer pagesRequested,
        int pagesDelivered,
        String bookLink,
        String notes,
        String status,
        LocalDateTime completedDate,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        boolean priority,
        LocalDateTime dueDate,
        String coverImageUrl,
        String category,
        LocalDateTime estimatedCompletionDate,
        long noteCount,
        List<ProgressPoint> progressPoints,
        int sameBookCount,
        List<String> sameBookUsers,
        String language,
        String generatedBookName,
        Long mergedIntoId,
        Long assigneeId,
        String assigneeName,
        List<BookFileResponse> files,
        int pagesOcr,
        int pagesTranslated,
        ReuseCandidateResponse reuseCandidate
) {
    public static AdminBookRequestResponse from(BookRequest request) {
        return from(request, 0, List.of());
    }

    public static AdminBookRequestResponse from(BookRequest request, long noteCount,
                                                List<ProgressPoint> progressPoints) {
        return from(request, noteCount, progressPoints, 0, List.of());
    }

    public static AdminBookRequestResponse from(BookRequest request, long noteCount,
                                                List<ProgressPoint> progressPoints,
                                                int sameBookCount,
                                                List<String> sameBookUsers) {
        return from(request, noteCount, progressPoints, sameBookCount, sameBookUsers,
                null, List.of());
    }

    public static AdminBookRequestResponse from(BookRequest request, long noteCount,
                                                List<ProgressPoint> progressPoints,
                                                int sameBookCount,
                                                List<String> sameBookUsers,
                                                String assigneeName,
                                                List<BookFileResponse> files) {
        return from(request, noteCount, progressPoints, sameBookCount, sameBookUsers,
                assigneeName, files, null);
    }

    public static AdminBookRequestResponse from(BookRequest request, long noteCount,
                                                List<ProgressPoint> progressPoints,
                                                int sameBookCount,
                                                List<String> sameBookUsers,
                                                String assigneeName,
                                                List<BookFileResponse> files,
                                                ReuseCandidateResponse reuseCandidate) {
        return new AdminBookRequestResponse(
                request.getId(),
                request.getUser().getId(),
                request.getUser().getLoginId(),
                request.getUser().getDisplayName(),
                request.getUser().getEmail(),
                request.getPersonName(),
                request.getEmail(),
                request.getBookTitle(),
                request.getRequestDate(),
                request.getPagesRequested(),
                request.getPagesDelivered(),
                request.getBookLink(),
                request.getNotes(),
                request.getStatus().name(),
                request.getCompletedDate(),
                request.getCreatedAt(),
                request.getUpdatedAt(),
                request.isPriority(),
                request.getDueDate(),
                request.getCoverImageUrl(),
                request.getCategory(),
                EtaCalculator.estimate(request),
                noteCount,
                progressPoints == null ? List.of() : progressPoints,
                sameBookCount,
                sameBookUsers == null ? List.of() : sameBookUsers,
                request.getLanguage(),
                request.getGeneratedBookName(),
                request.getMergedIntoId(),
                request.getAssigneeId(),
                assigneeName,
                files == null ? List.of() : files,
                request.getPagesOcr(),
                request.getPagesTranslated(),
                reuseCandidate
        );
    }
}
