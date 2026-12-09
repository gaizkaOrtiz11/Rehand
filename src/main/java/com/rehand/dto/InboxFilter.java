package com.rehand.dto;

import java.util.Locale;

/**
 * Filter of the inbox (GET parameter {@code show}): every conversation, only those with unread messages,
 * only those where the member is the buyer, or only those about the member's own listings.
 */
public enum InboxFilter {

    ALL("All", 0),
    UNREAD("Unread", 0),
    BUYING("Buying", 1),
    SELLING("Selling", 2);

    private final String label;
    private final int role;

    InboxFilter(String label, int role) {
        this.label = label;
        this.role = role;
    }

    public String getLabel() {
        return label;
    }

    /** Role code for the repository query: 0 any, 1 buyer, 2 seller. */
    public int getRole() {
        return role;
    }

    public boolean isUnreadOnly() {
        return this == UNREAD;
    }

    /** Lower-case value used in URLs ({@code ?show=unread}). */
    public String getParam() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Parses the GET parameter; anything unknown or empty means ALL. */
    public static InboxFilter parse(String value) {
        if (value == null || value.isBlank()) {
            return ALL;
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ALL;
        }
    }
}
