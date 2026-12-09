package com.rehand.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;

/**
 * Read-only queries of the admin area on {@code users}. A separate Spring Data interface (a second
 * repository for the same entity is allowed), so {@link UserRepository} stays as the accounts step left it.
 */
public interface AdminUserRepository extends Repository<User, Long> {

    /**
     * Search by e-mail or username. {@code q} is a LIKE pattern from {@code ListingService.likePattern}
     * ("%" matches everything); status and role are always bound (every value for "all").
     */
    @Query(value = "select u from User u where (lower(u.email) like :q escape '!' or lower(u.username) like :q escape '!') "
            + "and u.status in :statuses and u.role in :roles",
            countQuery = "select count(u) from User u where (lower(u.email) like :q escape '!' "
            + "or lower(u.username) like :q escape '!') and u.status in :statuses and u.role in :roles")
    Page<User> search(@Param("q") String q,
                      @Param("statuses") Collection<UserStatus> statuses,
                      @Param("roles") Collection<Role> roles,
                      Pageable pageable);

    long count();

    long countByStatus(UserStatus status);

    List<User> findTop5ByOrderByCreatedAtDescIdDesc();
}
