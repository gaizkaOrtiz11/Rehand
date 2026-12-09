package com.rehand.dto;

import com.rehand.domain.Listing;
import com.rehand.domain.Order;
import com.rehand.domain.User;

/**
 * "Message the other member" from an order page: either the conversation of the order's listing and buyer
 * already exists ({@link #getConversationId()} is set and the page redirects to it), or the page shows a
 * form for the first message.
 */
public class ChatStart {

    private final Order order;
    private final Long viewerId;
    private final Long conversationId;

    public ChatStart(Order order, Long viewerId, Long conversationId) {
        this.order = order;
        this.viewerId = viewerId;
        this.conversationId = conversationId;
    }

    public Order getOrder() {
        return order;
    }

    public Listing getListing() {
        return order.getListing();
    }

    public Long getConversationId() {
        return conversationId;
    }

    public boolean isExisting() {
        return conversationId != null;
    }

    public User getCounterpart() {
        return order.counterpartOf(viewerId);
    }

    public String getCounterpartInitials() {
        User other = getCounterpart();
        return Initials.of(other == null ? null : other.getUsername());
    }

    /** "seller" or "buyer": the role of the other member, for the page text. */
    public String getCounterpartRole() {
        return order.isBuyer(viewerId) ? "seller" : "buyer";
    }
}
