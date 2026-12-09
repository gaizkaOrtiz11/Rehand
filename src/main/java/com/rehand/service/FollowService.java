package com.rehand.service;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Follow;
import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.NotificationType;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.dto.FollowState;
import com.rehand.dto.FollowedSeller;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.FollowRepository;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.UserRepository;

/** Following sellers, and the "followed seller posted" alert. Nobody can follow themselves or a banned member. */
@Service
@Transactional(readOnly = true)
public class FollowService {

    public static final int PAGE_SIZE = 20;

    private final FollowRepository followRepository;
    private final UserRepository userRepository;
    private final ListingRepository listingRepository;
    private final NotificationService notificationService;

    public FollowService(FollowRepository followRepository, UserRepository userRepository,
                         ListingRepository listingRepository, NotificationService notificationService) {
        this.followRepository = followRepository;
        this.userRepository = userRepository;
        this.listingRepository = listingRepository;
        this.notificationService = notificationService;
    }

    /**
     * Follows the seller, or unfollows when the member already follows them.
     *
     * @return the new state (following and the new follower count)
     */
    @Transactional
    public FollowState toggle(Long followerId, Long sellerId) {
        if (Objects.equals(followerId, sellerId)) {
            throw new BusinessRuleException("You cannot follow yourself.");
        }
        User seller = userRepository.findById(sellerId)
                .orElseThrow(() -> new NotFoundException("User not found: " + sellerId));
        Optional<Follow> existing = followRepository.findById(new Follow.Key(followerId, sellerId));
        if (existing.isPresent()) {
            followRepository.delete(existing.get());
            followRepository.flush();
            return new FollowState(false, followRepository.countFollowers(sellerId), true);
        }
        if (seller.isBanned()) {
            throw new BusinessRuleException("This member cannot be followed.");
        }
        followRepository.saveAndFlush(new Follow(userRepository.getReferenceById(followerId), seller));
        return new FollowState(true, followRepository.countFollowers(sellerId), true);
    }

    /** Follower count and button state for the seller page (viewer null for guests). */
    public FollowState state(Long sellerId, Long viewerId) {
        long followers = followRepository.countFollowers(sellerId);
        if (viewerId == null || viewerId.equals(sellerId)) {
            return new FollowState(false, followers, false);
        }
        boolean following = followRepository.existsById(new Follow.Key(viewerId, sellerId));
        return new FollowState(following, followers, true);
    }

    /** One page (20) of the sellers the member follows, most recent first, with their available item count. */
    public Page<FollowedSeller> following(Long userId, int pageIndex) {
        return followRepository.findPageByFollower(userId, PageRequest.of(Math.max(pageIndex, 0), PAGE_SIZE))
                .map(f -> new FollowedSeller(f.getFollowed(),
                        listingRepository.countBySellerIdAndStatus(f.getFollowed().getId(), ListingStatus.ACTIVE),
                        f.getCreatedAt()));
    }

    /**
     * Tells every (not banned) follower of the seller about a newly published listing.
     * Runs inside the transaction that saves the listing.
     *
     * @return ids of the members that were notified
     */
    @Transactional
    public Set<Long> notifyFollowers(Listing listing) {
        Set<Long> notified = new LinkedHashSet<>();
        User seller = listing.getSeller();
        for (User follower : followRepository.findFollowers(seller.getId(), UserStatus.ACTIVE)) {
            if (follower.getId().equals(seller.getId()) || !notified.add(follower.getId())) {
                continue;
            }
            notificationService.notify(follower, NotificationType.SELLER_POSTED,
                    seller.getUsername() + " listed \"" + listing.getTitle() + "\" for " + euros(listing) + ".",
                    "/listings/" + listing.getId());
        }
        return notified;
    }

    static String euros(Listing listing) {
        return listing.getPrice() == null ? "" : "€" + listing.getPrice().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
