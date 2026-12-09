package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Favorite;
import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.User;
import com.rehand.dto.FavoriteState;
import com.rehand.exception.BusinessRuleException;
import com.rehand.repository.FavoriteRepository;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.UserRepository;

/** Plain JUnit and Mockito: the rules of {@link FavoriteService}. */
class FavoriteServiceTest {

    private static final long LISTING_ID = 1000L;
    private static final long SELLER_ID = 2L;
    private static final long MEMBER_ID = 3L;

    private FavoriteRepository favorites;
    private ListingRepository listings;
    private UserRepository users;
    private FavoriteService service;

    @BeforeEach
    void setUp() {
        favorites = mock(FavoriteRepository.class);
        listings = mock(ListingRepository.class);
        users = mock(UserRepository.class);
        service = new FavoriteService(favorites, listings, users);
        when(users.getReferenceById(MEMBER_ID)).thenReturn(user(MEMBER_ID));
        when(favorites.findById(any())).thenReturn(Optional.empty());
    }

    @Test
    void savesAListingOfSomebodyElse() {
        stored(ListingStatus.ACTIVE);
        when(favorites.countByListing(LISTING_ID)).thenReturn(1L);

        FavoriteState state = service.toggle(MEMBER_ID, LISTING_ID);

        assertThat(state.isFavorited()).isTrue();
        assertThat(state.getCount()).isEqualTo(1L);
        verify(favorites).saveAndFlush(any(Favorite.class));
    }

    @Test
    void secondToggleRemovesTheFavorite() {
        Listing l = stored(ListingStatus.ACTIVE);
        Favorite existing = new Favorite(user(MEMBER_ID), l);
        when(favorites.findById(new Favorite.Key(MEMBER_ID, LISTING_ID))).thenReturn(Optional.of(existing));

        FavoriteState state = service.toggle(MEMBER_ID, LISTING_ID);

        assertThat(state.isFavorited()).isFalse();
        verify(favorites).delete(existing);
        verify(favorites, never()).saveAndFlush(any(Favorite.class));
    }

    @Test
    void removedListingsCanStillBeUnsaved() {
        Listing l = stored(ListingStatus.REMOVED);
        Favorite existing = new Favorite(user(MEMBER_ID), l);
        when(favorites.findById(new Favorite.Key(MEMBER_ID, LISTING_ID))).thenReturn(Optional.of(existing));

        assertThat(service.toggle(MEMBER_ID, LISTING_ID).isFavorited()).isFalse();
    }

    @Test
    void ownListingCannotBeSaved() {
        stored(ListingStatus.ACTIVE);
        assertThatThrownBy(() -> service.toggle(SELLER_ID, LISTING_ID)).isInstanceOf(BusinessRuleException.class);
        verify(favorites, never()).saveAndFlush(any(Favorite.class));
    }

    @Test
    void hiddenListingCannotBeSaved() {
        stored(ListingStatus.HIDDEN);
        assertThatThrownBy(() -> service.toggle(MEMBER_ID, LISTING_ID)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void soldListingCanBeSaved() {
        stored(ListingStatus.SOLD);
        assertThat(service.toggle(MEMBER_ID, LISTING_ID).isFavorited()).isTrue();
    }

    @Test
    void guestsAndTheSellerSeeTheCountButNoButton() {
        Listing l = stored(ListingStatus.ACTIVE);
        when(favorites.countByListing(LISTING_ID)).thenReturn(2L);

        FavoriteState guest = service.state(l, null);
        assertThat(guest.isAllowed()).isFalse();
        assertThat(guest.getCountLabel()).isEqualTo("Saved by 2 members");

        assertThat(service.state(l, SELLER_ID).isAllowed()).isFalse();
        assertThat(service.state(l, MEMBER_ID).isAllowed()).isTrue();
    }

    private Listing stored(ListingStatus status) {
        Listing l = new Listing();
        ReflectionTestUtils.setField(l, "id", LISTING_ID);
        l.setSeller(user(SELLER_ID));
        l.setStatus(status);
        when(listings.findById(LISTING_ID)).thenReturn(Optional.of(l));
        return l;
    }

    private static User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("member" + id);
        return u;
    }
}
