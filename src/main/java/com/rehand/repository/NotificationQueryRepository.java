package com.rehand.repository;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Notification;

/**
 * Read side of the notifications page (step 7b). Kept apart from {@link NotificationRepository},
 * which the other services use to write notifications.
 */
public interface NotificationQueryRepository extends JpaRepository<Notification, Long> {

    @Query(value = "select n from Notification n where n.user.id = :userId order by n.createdAt desc, n.id desc",
            countQuery = "select count(n) from Notification n where n.user.id = :userId")
    Page<Notification> findPageByUser(@Param("userId") Long userId, Pageable pageable);

    @Query(value = "select n from Notification n where n.user.id = :userId and n.read = false "
            + "order by n.createdAt desc, n.id desc",
            countQuery = "select count(n) from Notification n where n.user.id = :userId and n.read = false")
    Page<Notification> findUnreadPageByUser(@Param("userId") Long userId, Pageable pageable);

    @Query("select n from Notification n where n.id = :id and n.user.id = :userId")
    Optional<Notification> findOwned(@Param("id") Long id, @Param("userId") Long userId);

    /** Marks every unread notification of the member as read in one UPDATE; returns the row count. */
    @Modifying
    @Query("update Notification n set n.read = true where n.user.id = :userId and n.read = false")
    int markAllRead(@Param("userId") Long userId);
}
