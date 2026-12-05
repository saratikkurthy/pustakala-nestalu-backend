package com.sarat.bookrequest.dto;

import com.sarat.bookrequest.model.BookRequest;

import java.time.LocalDateTime;
import java.util.List;

/** A user's own view of a book request. */
public record BookRequestResponse(
        Long id,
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
        Integer queuePosition,
        String language,
        String generatedBookName,
        Long mergedIntoId,
        Long assigneeId,
        String assigneeName,
        List<BookFileResponse> files,
        int pagesOcr,
        int pagesTranslated
) {
    public static BookRequestResponse from(BookRequest request) {
        return from(request, 0, List.of());
    }

    public static BookRequestResponse from(BookRequest request, long noteCount,
                                           List<ProgressPoint> progressPoints) {
        return from(request, noteCount, progressPoints, null);
    }

    public static BookRequestResponse from(BookRequest request, long noteCount,
                                           List<ProgressPoint> progressPoints,
                                           Integer queuePosition) {
        return from(request, noteCount, progressPoints, queuePosition, null, List.of());
    }

    public static BookRequestResponse from(BookRequest request, long noteCount,
                                           List<ProgressPoint> progressPoints,
                                           Integer queuePosition,
                                           String assigneeName,
                                           List<BookFileResponse> files) {
        return new BookRequestResponse(
                request.getId(),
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
                queuePosition,
                request.getLanguage(),
                request.getGeneratedBookName(),
                request.getMergedIntoId(),
                request.getAssigneeId(),
                assigneeName,
                files == null ? List.of() : files,
                request.getPagesOcr(),
                request.getPagesTranslated()
        );
    }
}
