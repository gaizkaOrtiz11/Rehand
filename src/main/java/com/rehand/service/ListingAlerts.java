package com.rehand.service;

import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Listing;

/**
 * Hook called by {@link ListingService#create} right after a listing is published: tells the seller's
 * followers (SELLER_POSTED) and the owners of matching saved searches (SEARCH_MATCH). A member who is
 * both gets one notification, the follower one. Runs in the publishing transaction.
 */
@Service
public class ListingAlerts {

    private final FollowService followService;
    private final SavedSearchService savedSearchService;

    public ListingAlerts(FollowService followService, SavedSearchService savedSearchService) {
        this.followService = followService;
        this.savedSearchService = savedSearchService;
    }

    @Transactional
    public void listingPublished(Listing listing) {
        Set<Long> followers = followService.notifyFollowers(listing);
        savedSearchService.notifyMatches(listing, followers);
    }
}
