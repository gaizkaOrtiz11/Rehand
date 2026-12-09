package com.rehand.dto;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.rehand.domain.Notification;
import com.rehand.domain.NotificationType;

/** One notification as the list page shows it: icon key, safe link and a relative time ("3 h ago"). */
public class NotificationRow {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final Long id;
    private final NotificationType type;
    private final String message;
    private final String link;
    private final boolean read;
    private final LocalDateTime createdAt;
    private final String relativeTime;

    public NotificationRow(Long id, NotificationType type, String message, String link, boolean read,
                           LocalDateTime createdAt, LocalDateTime now) {
        this.id = id;
        this.type = type;
        this.message = message;
        this.link = safeLink(link);
        this.read = read;
        this.createdAt = createdAt;
        this.relativeTime = relative(createdAt, now);
    }

    public static NotificationRow of(Notification n, LocalDateTime now) {
        return new NotificationRow(n.getId(), n.getType(), n.getMessage(), n.getLinkUrl(), n.isRead(),
                n.getCreatedAt(), now);
    }

    /**
     * The link if it is a path on this site ("/orders/12"), otherwise null. Rejects absolute URLs,
     * "//host" and backslash tricks, so a stored link can never send the member to another site.
     */
    public static String safeLink(String link) {
        if (link == null || link.isBlank()) {
            return null;
        }
        String l = link.trim();
        if (!l.startsWith("/") || l.startsWith("//") || l.indexOf('\\') >= 0 || l.contains("://")) {
            return null;
        }
        for (int i = 0; i < l.length(); i++) {
            if (Character.isWhitespace(l.charAt(i)) || Character.isISOControl(l.charAt(i))) {
                return null;
            }
        }
        return l;
    }

    /** "just now", "12 min ago", "3 h ago", "yesterday", "4 days ago", then the date. */
    public static String relative(LocalDateTime then, LocalDateTime now) {
        if (then == null || now == null) {
            return "";
        }
        long minutes = Duration.between(then, now).toMinutes();
        if (minutes < 1) {
            return "just now";
        }
        if (minutes < 60) {
            return minutes + " min ago";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return hours + " h ago";
        }
        long days = hours / 24;
        if (days == 1) {
            return "yesterday";
        }
        if (days < 7) {
            return days + " days ago";
        }
        return then.format(DATE);
    }

    /** Key of the icon drawn in the template (one per group of notification types). */
    public String getIcon() {
        if (type == null) {
            return "bell";
        }
        switch (type) {
            case NEW_MESSAGE:
                return "message";
            case OFFER_RECEIVED:
            case OFFER_ANSWERED:
                return "offer";
            case ITEM_SOLD:
            case ORDER_STATUS:
                return "order";
            case NEW_REVIEW:
                return "review";
            case SELLER_POSTED:
                return "seller";
            case SEARCH_MATCH:
                return "search";
            case LISTING_REMOVED:
                return "removed";
            default:
                return "bell";
        }
    }

    /** Short label for screen readers and the icon tooltip. */
    public String getTypeLabel() {
        switch (getIcon()) {
            case "message":
                return "Message";
            case "offer":
                return "Offer";
            case "order":
                return "Order";
            case "review":
                return "Review";
            case "seller":
                return "New listing from a seller you follow";
            case "search":
                return "Saved search match";
            case "removed":
                return "Listing removed";
            default:
                return "Notification";
        }
    }

    public Long getId() {
        return id;
    }

    public NotificationType getType() {
        return type;
    }

    public String getMessage() {
        return message;
    }

    public String getLink() {
        return link;
    }

    public boolean isRead() {
        return read;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getRelativeTime() {
        return relativeTime;
    }
}
