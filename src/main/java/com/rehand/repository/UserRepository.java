package com.rehand.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    /** Used by AdminBootstrap (is there an active admin?) and account deletion (the last admin cannot leave). */
    long countByRoleAndStatus(Role role, UserStatus status);
}
