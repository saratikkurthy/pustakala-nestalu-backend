package com.sarat.bookrequest.repository;

import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByLoginId(String loginId);

    /** For forgot-password: find accounts by email (case-insensitive).
     *  Emails are not unique, so this returns a list. */
    List<AppUser> findByEmailIgnoreCase(String email);

    boolean existsByLoginId(String loginId);

    boolean existsByRole(Role role);

    long countByRole(Role role);

    long countByEnabledTrue();

    List<AppUser> findAllByOrderByCreatedAtAsc();

    List<AppUser> findByRole(Role role);

    List<AppUser> findByRoleAndEnabledTrue(Role role);
}
