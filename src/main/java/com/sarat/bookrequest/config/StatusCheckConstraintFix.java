package com.sarat.bookrequest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the database CHECK constraint on book_requests.status in sync
 * with the RequestStatus enum. Hibernate creates a check constraint
 * listing the enum values when the table is first created, but
 * ddl-auto=update never alters it when a new enum value (OCR) is
 * added later — saving the new value then fails with a constraint
 * violation. This runner drops any status check constraint and
 * re-adds it with the full current value list. Idempotent; safe to
 * run at every startup. Failures are logged, never fatal.
 */
@Component
public class StatusCheckConstraintFix implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(StatusCheckConstraintFix.class);

    private static final String VALUES =
            "'NEW','IN_PROGRESS','OCR','TRANSLATION','PDF_GENERATION','REJECTED','COMPLETED'";

    private final JdbcTemplate jdbc;

    public StatusCheckConstraintFix(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        try {
            List<String> constraints = jdbc.queryForList(
                    "SELECT conname FROM pg_constraint "
                            + "WHERE conrelid = 'book_requests'::regclass AND contype = 'c' "
                            + "AND pg_get_constraintdef(oid) LIKE '%status%'",
                    String.class);
            for (String name : constraints) {
                jdbc.execute("ALTER TABLE book_requests DROP CONSTRAINT \"" + name + "\"");
            }
            jdbc.execute("ALTER TABLE book_requests ADD CONSTRAINT book_requests_status_check "
                    + "CHECK (status IN (" + VALUES + "))");
            log.info("Status check constraint refreshed (dropped {}, re-added with OCR, TRANSLATION, PDF_GENERATION).",
                    constraints.size());
        } catch (Exception e) {
            // Non-Postgres database (e.g. tests) or table not created yet:
            // the enum is still validated in Java, so just log and continue.
            log.warn("Status check constraint fix skipped: {}", e.getMessage());
        }
    }
}
