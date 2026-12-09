package com.rehand.dto;

import com.rehand.domain.Review;

/**
 * The review block of the order page for one viewer: the review they wrote (if any), the one they
 * received (if any) and whether the form is shown. Only the two parties of a COMPLETED order see it.
 */
public class ReviewPanel {

    private final boolean visible;
    private final boolean canReview;
    private final Review mine;
    private final Review theirs;
    private final String counterpartName;

    public ReviewPanel(boolean visible, boolean canReview, Review mine, Review theirs, String counterpartName) {
        this.visible = visible;
        this.canReview = canReview;
        this.mine = mine;
        this.theirs = theirs;
        this.counterpartName = counterpartName;
    }

    /** Nothing to show (order not completed, or the viewer is not a party). */
    public static ReviewPanel hidden() {
        return new ReviewPanel(false, false, null, null, null);
    }

    public boolean isVisible() {
        return visible;
    }

    public boolean isCanReview() {
        return canReview;
    }

    public Review getMine() {
        return mine;
    }

    public Review getTheirs() {
        return theirs;
    }

    public String getCounterpartName() {
        return counterpartName;
    }
}
