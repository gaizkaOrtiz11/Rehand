package com.rehand.dto;

import java.util.List;

import com.rehand.domain.Conversation;
import com.rehand.domain.Listing;
import com.rehand.domain.User;

/**
 * The thread page: the conversation, its bubbles and what the viewer may do. An administrator who is not
 * a member of the conversation reads it for moderation and cannot reply ({@link #isAdminView()}); the
 * bubbles then put the seller on the right and the buyer on the left.
 */
public class ConversationView {

    private final Conversation conversation;
    private final List<ChatEntry> entries;
    private final Long viewerId;
    private final boolean adminView;
    private final String closedReason;

    /**
     * @param closedReason why the viewer cannot reply (banned account, removed listing), or null
     */
    public ConversationView(Conversation conversation, List<ChatEntry> entries, Long viewerId,
                            boolean adminView, String closedReason) {
        this.conversation = conversation;
        this.entries = entries;
        this.viewerId = viewerId;
        this.adminView = adminView;
        this.closedReason = closedReason;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public Listing getListing() {
        return conversation.getListing();
    }

    public List<ChatEntry> getEntries() {
        return entries;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public boolean isAdminView() {
        return adminView;
    }

    public boolean isBuyer() {
        return conversation.isBuyer(viewerId);
    }

    public boolean isSeller() {
        return conversation.isSeller(viewerId);
    }

    /** The other member (for an administrator: the buyer). */
    public User getCounterpart() {
        return adminView ? conversation.getBuyer() : conversation.counterpartOf(viewerId);
    }

    public String getCounterpartInitials() {
        User other = getCounterpart();
        return Initials.of(other == null ? null : other.getUsername());
    }

    /** "Seller" or "Buyer": the role of the other member. */
    public String getCounterpartRole() {
        return isBuyer() ? "Seller" : "Buyer";
    }

    public boolean isCanReply() {
        return !adminView && closedReason == null;
    }

    public String getClosedReason() {
        return closedReason;
    }

    /** Id of the newest message (0 for an empty thread): the polling script asks for newer ones. */
    public long getLastMessageId() {
        return entries.isEmpty() ? 0L : entries.get(entries.size() - 1).getMessage().getId();
    }

    /** ISO date of the newest message, so the script knows when a new day starts. */
    public String getLastDay() {
        return entries.isEmpty() ? "" : entries.get(entries.size() - 1).getDay();
    }
}
