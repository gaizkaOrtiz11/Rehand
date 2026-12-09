package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Category;
import com.rehand.domain.ItemCondition;
import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.NotificationType;
import com.rehand.domain.SavedSearch;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.dto.ListingSearchCriteria;
import com.rehand.dto.SavedSearchRow;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.CategoryRepository;
import com.rehand.repository.SavedSearchRepository;
import com.rehand.repository.UserRepository;

/** Plain JUnit and Mockito: saving, listing and matching saved searches. */
class SavedSearchServiceTest {

    private static final long MEMBER_ID = 3L;

    private SavedSearchRepository searches;
    private CategoryRepository categories;
    private UserRepository users;
    private NotificationService notifications;
    private SavedSearchService service;
    private Category audio;

    @BeforeEach
    void setUp() {
        searches = mock(SavedSearchRepository.class);
        categories = mock(CategoryRepository.class);
        users = mock(UserRepository.class);
        notifications = mock(NotificationService.class);
        service = new SavedSearchService(searches, categories, users, notifications);
        audio = new Category();
        ReflectionTestUtils.setField(audio, "id", 23L);
        audio.setSlug("audio-headphones");
        audio.setName("Audio and headphones");
        when(categories.findBySlug("audio-headphones")).thenReturn(Optional.of(audio));
        when(users.getReferenceById(MEMBER_ID)).thenReturn(user(MEMBER_ID));
        when(searches.save(any(SavedSearch.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void savesTheBrowseFiltersInTheTableColumns() {
        ListingSearchCriteria c = new ListingSearchCriteria();
        c.setQ("  wireless  ");
        c.setCategory("audio-headphones");
        c.setMinPrice(new BigDecimal("80"));
        c.setMaxPrice(new BigDecimal("20"));
        c.setConditions(List.of(ItemCondition.GOOD));
        c.setCity("Kaunas");

        SavedSearch s = service.create(MEMBER_ID, " Headphones ", c, true);

        assertThat(s.getName()).isEqualTo("Headphones");
        assertThat(s.getKeyword()).isEqualTo("wireless");
        assertThat(s.getCategory()).isSameAs(audio);
        assertThat(s.getMinPrice()).isEqualByComparingTo("20");
        assertThat(s.getMaxPrice()).isEqualByComparingTo("80");
        assertThat(s.getCondition()).isEqualTo(ItemCondition.GOOD);
        assertThat(s.getCity()).isEqualTo("Kaunas");
        assertThat(s.isNotify()).isTrue();
    }

    @Test
    void severalConditionsAreNotStoredAndReported() {
        ListingSearchCriteria c = new ListingSearchCriteria();
        c.setQ("lamp");
        c.setConditions(List.of(ItemCondition.GOOD, ItemCondition.NEW));
        c.setBrand("Ikea");
        assertThat(SavedSearchService.fromCriteria(c).getCondition()).isNull();
        assertThat(SavedSearchService.unsavedFilters(c)).containsExactly("several conditions", "brand");
    }

    @Test
    void nameIsRequiredAndAtMostSixtyCharacters() {
        ListingSearchCriteria c = criteria("lamp");
        assertThatThrownBy(() -> service.create(MEMBER_ID, "   ", c, true)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.create(MEMBER_ID, "x".repeat(61), c, true))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(service.create(MEMBER_ID, "x".repeat(60), c, true).getName()).hasSize(60);
    }

    @Test
    void aSearchWithoutFiltersIsRefused() {
        assertThatThrownBy(() -> service.create(MEMBER_ID, "Everything", new ListingSearchCriteria(), true))
                .isInstanceOf(BusinessRuleException.class);
        verify(searches, never()).save(any(SavedSearch.class));
    }

    @Test
    void atMostTwentySavedSearches() {
        when(searches.countByUserId(MEMBER_ID)).thenReturn(20L);
        assertThatThrownBy(() -> service.create(MEMBER_ID, "One more", criteria("lamp"), true))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void unknownCategoryIsRefused() {
        ListingSearchCriteria c = new ListingSearchCriteria();
        c.setCategory("no-such-slug");
        assertThatThrownBy(() -> service.create(MEMBER_ID, "Gone", c, true)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void runUrlUsesTheBrowseParameters() {
        SavedSearch s = new SavedSearch();
        s.setKeyword("oak chair");
        s.setCategory(audio);
        s.setMaxPrice(new BigDecimal("60.00"));
        s.setCondition(ItemCondition.GOOD);
        assertThat(SavedSearchRow.runUrl(s))
                .isEqualTo("/listings?q=oak%20chair&category=audio-headphones&maxPrice=60.00&conditions=GOOD");
    }

    @Test
    void othersCannotChangeMySearch() {
        when(searches.findOwned(9000L, 2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.delete(2L, 9000L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void oneMatchNotificationPerMemberAndFollowersAreSkipped() {
        User seller = user(2L);
        User owner = user(MEMBER_ID);
        User follower = user(4L);
        Listing listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", 1009L);
        listing.setSeller(seller);
        listing.setTitle("Studio headphones with case");
        listing.setDescription("Wired studio headphones.");
        listing.setPrice(new BigDecimal("48.00"));
        listing.setCondition(ItemCondition.GOOD);
        listing.setCity("Kaunas");
        listing.setCategory(audio);
        listing.setStatus(ListingStatus.ACTIVE);

        SavedSearch first = search(owner, "headphones");
        SavedSearch second = search(owner, "studio");
        SavedSearch noMatch = search(owner, "bicycle");
        SavedSearch followers = search(follower, "headphones");
        when(searches.findAlertCandidates(2L, UserStatus.ACTIVE, listing.getPrice(), ItemCondition.GOOD))
                .thenReturn(List.of(noMatch, first, second, followers));

        Set<Long> notified = service.notifyMatches(listing, Set.of(4L));

        assertThat(notified).containsExactly(MEMBER_ID);
        verify(notifications, times(1)).notify(eq(owner), eq(NotificationType.SEARCH_MATCH), anyString(), eq("/listings/1009"));
        verify(notifications, never()).notify(eq(follower), any(), anyString(), anyString());
    }

    private static SavedSearch search(User owner, String keyword) {
        SavedSearch s = new SavedSearch();
        s.setUser(owner);
        s.setName("Search " + keyword);
        s.setKeyword(keyword);
        return s;
    }

    private static ListingSearchCriteria criteria(String q) {
        ListingSearchCriteria c = new ListingSearchCriteria();
        c.setQ(q);
        return c;
    }

    private static User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("member" + id);
        return u;
    }
}
