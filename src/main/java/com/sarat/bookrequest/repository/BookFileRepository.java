package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.BookFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookFileRepository extends JpaRepository<BookFile, Long> {

    List<BookFile> findByRequestIdOrderByCreatedAtAsc(Long requestId);

    List<BookFile> findByRequestIdInOrderByCreatedAtAsc(List<Long> requestIds);
}
