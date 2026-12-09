package com.rehand.dto;

import java.time.LocalDate;

import com.rehand.domain.Conversation;
import com.rehand.domain.Listing;
import com.rehand.domain.Message;
import com.rehand.domain.User;

/** One row of the inbox: a conversation seen by one of its members, with its latest message. */
public class ConversationRow {

    public static final int SNIPPET_LENGTH = 90;

    private final Message last;
    private final Long viewerId;
    private final long unread;
    private final LocalDate today;

    public ConversationRow(Message last, Long viewerId, long unread, LocalDate today) {
        this.last = last;
        this.viewerId = viewerId;
        this.unread = unread;
        this.today = today;
    }

    public Conversation getConversation() {
        return last.getConversation();
    }

    public Listing getListing() {
        return getConversation().getListing();
    }

    public Message getLastMessage() {
        return last;
    }

    /** The other member of the conversation. */
    public User getCounterpart() {
        return getConversation().counterpartOf(viewerId);
    }

    public String getCounterpartInitials() {
        User other = getCounterpart();
        return Initials.of(other == null ? null : other.getUsername());
    }

    /** True when the viewer is the buyer (the row shows "Buying"), false when it is the viewer's listing. */
    public boolean isBuying() {
        return getConversation().isBuyer(viewerId);
    }

    public boolean isLastFromMe() {
        return last.isFrom(viewerId);
    }

    public long getUnread() {
        return unread;
    }

    public boolean isHasUnread() {
        return unread > 0;
    }

    public String getSnippet() {
        return ChatTime.snippet(last.getBody(), SNIPPET_LENGTH);
    }

    public String getWhen() {
        return ChatTime.when(last.getSentAt(), today);
    }
}
