package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Follow;
import com.rehand.domain.Listing;
import com.rehand.domain.NotificationType;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.dto.FollowState;
import com.rehand.exception.BusinessRuleException;
import com.rehand.repository.FollowRepository;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.UserRepository;

/** Plain JUnit and Mockito: the rules of {@link FollowService}. */
class FollowServiceTest {

    private static final long SELLER_ID = 3L;
    private static final long MEMBER_ID = 2L;

    private FollowRepository follows;
    private UserRepository users;
    private ListingRepository listings;
    private NotificationService notifications;
    private FollowService service;
    private User seller;

    @BeforeEach
    void setUp() {
        follows = mock(FollowRepository.class);
        users = mock(UserRepository.class);
        listings = mock(ListingRepository.class);
        notifications = mock(NotificationService.class);
        service = new FollowService(follows, users, listings, notifications);
        seller = user(SELLER_ID, "mikel_b");
        when(users.findById(SELLER_ID)).thenReturn(Optional.of(seller));
        when(users.getReferenceById(MEMBER_ID)).thenReturn(user(MEMBER_ID, "ausra_k"));
        when(follows.findById(any())).thenReturn(Optional.empty());
    }

    @Test
    void nobodyCanFollowThemselves() {
        assertThatThrownBy(() -> service.toggle(SELLER_ID, SELLER_ID)).isInstanceOf(BusinessRuleException.class);
        verify(follows, never()).saveAndFlush(any(Follow.class));
    }

    @Test
    void followThenUnfollow() {
        when(follows.countFollowers(SELLER_ID)).thenReturn(1L);
        FollowState on = service.toggle(MEMBER_ID, SELLER_ID);
        assertThat(on.isFollowing()).isTrue();
        assertThat(on.getFollowers()).isEqualTo(1L);
        verify(follows).saveAndFlush(any(Follow.class));

        Follow existing = new Follow(user(MEMBER_ID, "ausra_k"), seller);
        when(follows.findById(new Follow.Key(MEMBER_ID, SELLER_ID))).thenReturn(Optional.of(existing));
        assertThat(service.toggle(MEMBER_ID, SELLER_ID).isFollowing()).isFalse();
        verify(follows).delete(existing);
    }

    @Test
    void bannedMembersCannotBeFollowed() {
        seller.setStatus(UserStatus.BANNED);
        assertThatThrownBy(() -> service.toggle(MEMBER_ID, SELLER_ID)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void sellerPageStateForGuestsAndTheSellerHasNoButton() {
        assertThat(service.state(SELLER_ID, null).isAllowed()).isFalse();
        assertThat(service.state(SELLER_ID, SELLER_ID).isAllowed()).isFalse();
        assertThat(service.state(SELLER_ID, MEMBER_ID).isAllowed()).isTrue();
    }

    @Test
    void newListingNotifiesEveryFollowerOnce() {
        User follower = user(MEMBER_ID, "ausra_k");
        when(follows.findFollowers(SELLER_ID, UserStatus.ACTIVE)).thenReturn(List.of(follower, follower));
        Listing listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", 1020L);
        listing.setSeller(seller);
        listing.setTitle("Set of two oak chairs");
        listing.setPrice(new BigDecimal("60"));

        Set<Long> notified = service.notifyFollowers(listing);

        assertThat(notified).containsExactly(MEMBER_ID);
        verify(notifications).notify(eq(follower), eq(NotificationType.SELLER_POSTED),
                contains("€60.00"), eq("/listings/1020"));
    }

    private static User user(long id, String name) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername(name);
        u.setStatus(UserStatus.ACTIVE);
        return u;
    }
}
