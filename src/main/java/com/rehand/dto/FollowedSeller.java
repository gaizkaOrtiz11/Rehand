package com.rehand.dto;

import java.time.LocalDateTime;

import com.rehand.domain.User;

/** One row of the "Following" page. */
public class FollowedSeller {

    private final User seller;
    private final long activeCount;
    private final LocalDateTime since;

    public FollowedSeller(User seller, long activeCount, LocalDateTime since) {
        this.seller = seller;
        this.activeCount = activeCount;
        this.since = since;
    }

    public User getSeller() {
        return seller;
    }

    public long getActiveCount() {
        return activeCount;
    }

    public LocalDateTime getSince() {
        return since;
    }

    public String getInitials() {
        return Initials.of(seller.getUsername());
    }

    public String getActiveLabel() {
        return activeCount == 0 ? "Nothing for sale right now"
                : activeCount + (activeCount == 1 ? " item for sale" : " items for sale");
    }
}
