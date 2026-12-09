package com.rehand.dto;

import com.rehand.domain.Message;

/**
 * One bubble of a thread. {@code dayLabel} is set on the first message of each day (the page then shows
 * a date divider before it); {@code firstUnread} marks the first message the viewer had not read yet.
 */
public class ChatEntry {

    private final Message message;
    private final boolean mine;
    private final String dayLabel;
    private final boolean firstUnread;

    public ChatEntry(Message message, boolean mine, String dayLabel, boolean firstUnread) {
        this.message = message;
        this.mine = mine;
        this.dayLabel = dayLabel;
        this.firstUnread = firstUnread;
    }

    public Message getMessage() {
        return message;
    }

    /** Right-hand bubble: written by the viewer (for an administrator: written by the seller). */
    public boolean isMine() {
        return mine;
    }

    public boolean isNewDay() {
        return dayLabel != null;
    }

    public String getDayLabel() {
        return dayLabel;
    }

    /** ISO date of the message, for the divider's datetime attribute and the script ("2026-12-06"). */
    public String getDay() {
        return message.getSentAt() == null ? "" : message.getSentAt().toLocalDate().toString();
    }

    public String getTime() {
        return ChatTime.time(message.getSentAt());
    }

    public boolean isFirstUnread() {
        return firstUnread;
    }

    public String getSenderName() {
        return message.getSender() == null ? "" : message.getSender().getUsername();
    }
}
