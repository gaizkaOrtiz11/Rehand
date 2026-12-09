package com.rehand.dto;

/** Follow button of the seller page: follower count, whether the viewer follows, and whether they may. */
public class FollowState {

    private final boolean following;
    private final long followers;
    private final boolean allowed;

    public FollowState(boolean following, long followers, boolean allowed) {
        this.following = following;
        this.followers = followers;
        this.allowed = allowed;
    }

    public boolean isFollowing() {
        return following;
    }

    public long getFollowers() {
        return followers;
    }

    public boolean isAllowed() {
        return allowed;
    }

    public String getFollowersLabel() {
        return followers == 1 ? "follower" : "followers";
    }
}
