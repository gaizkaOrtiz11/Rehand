package com.rehand.dto;

/**
 * Favorite button of the listing page: whether the viewer saved the listing, how many members did,
 * and whether the viewer may save it at all (logged in and not the seller).
 */
public class FavoriteState {

    private final boolean favorited;
    private final long count;
    private final boolean allowed;

    public FavoriteState(boolean favorited, long count, boolean allowed) {
        this.favorited = favorited;
        this.count = count;
        this.allowed = allowed;
    }

    public boolean isFavorited() {
        return favorited;
    }

    public long getCount() {
        return count;
    }

    public boolean isAllowed() {
        return allowed;
    }

    /** "Saved by 1 member" / "Saved by 3 members" / "Nobody saved this yet". */
    public String getCountLabel() {
        if (count == 0) {
            return "Nobody saved this yet";
        }
        return "Saved by " + count + (count == 1 ? " member" : " members");
    }
}
