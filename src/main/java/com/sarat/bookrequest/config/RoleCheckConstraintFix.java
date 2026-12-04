package com.sarat.bookrequest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Keeps the database CHECK constraint on users.role in sync with the
 * Role enum. Hibernate creates a check constraint listing the enum
 * values when the table is first created, but ddl-auto=update never
 * alters it when a new enum value (HELPER) is added later — saving a
 * user with the new role then fails with a constraint violation.
 * This runner drops any role check constraint and re-adds it with
 * the full current value list. Idempotent; safe to run at every
 * startup. Failures are logged, never fatal. (Mirror of
 * StatusCheckConstraintFix.)
 */
@Component
public class RoleCheckConstraintFix implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RoleCheckConstraintFix.class);

    private static final String VALUES = "'ADMIN','HELPER','USER'";

    private final JdbcTemplate jdbc;

    public RoleCheckConstraintFix(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        try {
            List<String> constraints = jdbc.queryForList(
                    "SELECT conname FROM pg_constraint "
                            + "WHERE conrelid = 'users'::regclass AND contype = 'c' "
                            + "AND pg_get_constraintdef(oid) LIKE '%role%'",
                    String.class);
            for (String name : constraints) {
                jdbc.execute("ALTER TABLE users DROP CONSTRAINT \"" + name + "\"");
            }
            jdbc.execute("ALTER TABLE users ADD CONSTRAINT users_role_check "
                    + "CHECK (role IN (" + VALUES + "))");
            log.info("Role check constraint refreshed (dropped {}, re-added with HELPER).",
                    constraints.size());
        } catch (Exception e) {
            log.warn("Role check constraint fix skipped: {}", e.getMessage());
        }
    }
}
