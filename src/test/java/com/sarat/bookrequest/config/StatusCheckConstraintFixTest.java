package com.sarat.bookrequest.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatusCheckConstraintFixTest {

    @Mock
    private JdbcTemplate jdbc;

    @InjectMocks
    private StatusCheckConstraintFix fix;

    @Test
    void run_readdsConstraintWithAllStatusesIncludingTranslationAndPdfGeneration() {
        when(jdbc.queryForList(anyString(), eq(String.class)))
                .thenReturn(List.of("book_requests_status_check"));

        fix.run();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc, atLeastOnce()).execute(sql.capture());
        String addConstraint = sql.getAllValues().stream()
                .filter(s -> s.contains("ADD CONSTRAINT"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no ADD CONSTRAINT executed"));
        assertTrue(addConstraint.contains("'NEW'"), addConstraint);
        assertTrue(addConstraint.contains("'IN_PROGRESS'"), addConstraint);
        assertTrue(addConstraint.contains("'OCR'"), addConstraint);
        assertTrue(addConstraint.contains("'TRANSLATION'"), addConstraint);
        assertTrue(addConstraint.contains("'PDF_GENERATION'"), addConstraint);
        assertTrue(addConstraint.contains("'REJECTED'"), addConstraint);
        assertTrue(addConstraint.contains("'COMPLETED'"), addConstraint);
    }
}
