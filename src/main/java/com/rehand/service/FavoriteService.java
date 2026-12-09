package com.rehand.service;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Favorite;
import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.dto.FavoriteState;
import com.rehand.dto.ListingSearchCriteria;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.FavoriteRepository;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.UserRepository;

/**
 * Favorites (saved listings). A member can save a listing once, never their own, and only while it is
 * publicly visible (available, reserved or sold). Removing a favorite is always allowed.
 */
@Service
@Transactional(readOnly = true)
public class FavoriteService {

    /** Statuses a listing may have to be saved, and to appear on the favorites page. */
    static final List<ListingStatus> VISIBLE = List.of(ListingStatus.ACTIVE, ListingStatus.RESERVED, ListingStatus.SOLD);

    private final FavoriteRepository favoriteRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;

    public FavoriteService(FavoriteRepository favoriteRepository, ListingRepository listingRepository,
                           UserRepository userRepository) {
        this.favoriteRepository = favoriteRepository;
        this.listingRepository = listingRepository;
        this.userRepository = userRepository;
    }

    /**
     * Saves the listing, or removes it when it is already saved.
     *
     * @return the new state (favorited and the new count)
     * @throws BusinessRuleException own listing, or the listing is hidden or deleted
     */
    @Transactional
    public FavoriteState toggle(Long userId, Long listingId) {
        Listing listing = listingRepository.findById(listingId)
                .orElseThrow(() -> new NotFoundException("Listing not found: " + listingId));
        Optional<Favorite> existing = favoriteRepository.findById(new Favorite.Key(userId, listingId));
        if (existing.isPresent()) {
            favoriteRepository.delete(existing.get());
            favoriteRepository.flush();
            return new FavoriteState(false, favoriteRepository.countByListing(listingId), true);
        }
        if (listing.isOwnedBy(userId)) {
            throw new BusinessRuleException("You cannot save your own listing.");
        }
        if (!VISIBLE.contains(listing.getStatus())) {
            throw new BusinessRuleException("This listing is no longer available.");
        }
        favoriteRepository.saveAndFlush(new Favorite(userRepository.getReferenceById(userId), listing));
        return new FavoriteState(true, favoriteRepository.countByListing(listingId), true);
    }

    /** State of the favorite button for a viewer (null for guests). */
    public FavoriteState state(Listing listing, Long viewerId) {
        long count = favoriteRepository.countByListing(listing.getId());
        if (viewerId == null) {
            return new FavoriteState(false, count, false);
        }
        boolean favorited = favoriteRepository.existsById(new Favorite.Key(viewerId, listing.getId()));
        boolean allowed = !listing.isOwnedBy(viewerId) && (favorited || VISIBLE.contains(listing.getStatus()));
        return new FavoriteState(favorited, count, allowed);
    }

    /** One page (12) of the member's saved listings, newest first; hidden and deleted listings are left out. */
    public Page<Listing> myFavorites(Long userId, int pageIndex) {
        Pageable pageable = PageRequest.of(Math.max(pageIndex, 0), ListingSearchCriteria.PAGE_SIZE);
        Page<Listing> page = favoriteRepository.findPageByUser(userId, VISIBLE, pageable).map(Favorite::getListing);
        for (Listing l : page.getContent()) {
            l.getFirstPhotoPath();
        }
        return page;
    }
}
