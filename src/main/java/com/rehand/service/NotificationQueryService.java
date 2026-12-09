package com.rehand.service;

import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Notification;
import com.rehand.dto.NotificationRow;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.NotificationQueryRepository;

/** The notifications page: list (own only, newest first), mark one as read, mark all as read. */
@Service
@Transactional(readOnly = true)
public class NotificationQueryService {

    public static final int PAGE_SIZE = 20;

    private final NotificationQueryRepository repository;

    public NotificationQueryService(NotificationQueryRepository repository) {
        this.repository = repository;
    }

    /** One page of the member's notifications, 20 per page; only the unread ones when {@code unreadOnly}. */
    public Page<NotificationRow> page(Long userId, boolean unreadOnly, int pageIndex) {
        Pageable pageable = PageRequest.of(Math.max(pageIndex, 0), PAGE_SIZE);
        Page<Notification> page = unreadOnly
                ? repository.findUnreadPageByUser(userId, pageable)
                : repository.findPageByUser(userId, pageable);
        LocalDateTime now = LocalDateTime.now();
        return page.map(n -> NotificationRow.of(n, now));
    }

    /**
     * Marks one of the member's notifications as read.
     *
     * @return the notification's link if it is a path on this site, otherwise null
     * @throws NotFoundException unknown id or somebody else's notification
     */
    @Transactional
    public String markRead(Long userId, Long id) {
        Notification n = repository.findOwned(id, userId)
                .orElseThrow(() -> new NotFoundException("Notification not found: " + id));
        n.markRead();
        return NotificationRow.safeLink(n.getLinkUrl());
    }

    /** Marks every unread notification of the member as read; returns how many changed. */
    @Transactional
    public int markAllRead(Long userId) {
        return repository.markAllRead(userId);
    }
}
