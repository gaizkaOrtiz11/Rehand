package com.rehand.dto;

/** Unread counters for the header badges (added to every page model by {@code NavCountsAdvice}). */
public class NavCounts {

    private final long unreadNotifications;
    private final long unreadMessages;

    public NavCounts(long unreadNotifications, long unreadMessages) {
        this.unreadNotifications = unreadNotifications;
        this.unreadMessages = unreadMessages;
    }

    public long getUnreadNotifications() {
        return unreadNotifications;
    }

    public long getUnreadMessages() {
        return unreadMessages;
    }
}
