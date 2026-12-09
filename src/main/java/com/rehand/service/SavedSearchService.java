package com.rehand.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Category;
import com.rehand.domain.Listing;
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

/**
 * Saved searches: store the current browse filters under a name, list, run, switch alerts on or off,
 * delete, and the SEARCH_MATCH alert when a new listing matches. The table keeps keyword, category,
 * price range, one condition and city; size, color, brand and "include sold" are not stored.
 */
@Service
@Transactional(readOnly = true)
public class SavedSearchService {

    private final SavedSearchRepository savedSearchRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public SavedSearchService(SavedSearchRepository savedSearchRepository, CategoryRepository categoryRepository,
                              UserRepository userRepository, NotificationService notificationService) {
        this.savedSearchRepository = savedSearchRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    /**
     * Saves the filters of the browse page.
     *
     * @throws BusinessRuleException bad name, no filter set, unknown category, or 20 searches already saved
     */
    @Transactional
    public SavedSearch create(Long userId, String name, ListingSearchCriteria criteria, boolean notify) {
        String cleanName = name == null ? "" : name.trim();
        if (cleanName.isEmpty()) {
            throw new BusinessRuleException("Give the search a name.");
        }
        if (cleanName.length() > SavedSearch.NAME_MAX) {
            throw new BusinessRuleException("The name can be up to " + SavedSearch.NAME_MAX + " characters.");
        }
        if (savedSearchRepository.countByUserId(userId) >= SavedSearch.MAX_PER_USER) {
            throw new BusinessRuleException("You can keep up to " + SavedSearch.MAX_PER_USER
                    + " saved searches. Delete one before saving another.");
        }
        SavedSearch s = fromCriteria(criteria);
        if (criteria.getCategory() != null && !criteria.getCategory().isBlank()) {
            Category category = categoryRepository.findBySlug(criteria.getCategory().trim())
                    .orElseThrow(() -> new BusinessRuleException("That category does not exist any more."));
            s.setCategory(category);
        }
        if (!s.hasFilters()) {
            throw new BusinessRuleException("Choose at least one filter (keyword, category, price, condition or city) before saving the search.");
        }
        s.setUser(userRepository.getReferenceById(userId));
        s.setName(cleanName);
        s.setNotify(notify);
        return savedSearchRepository.save(s);
    }

    /**
     * The stored columns for the given browse filters, except the category (create() resolves its slug).
     * Negative prices are dropped, a reversed range is swapped, one condition is kept (several are not
     * stored, see {@link #unsavedFilters}), text is trimmed and cut to the column size.
     */
    static SavedSearch fromCriteria(ListingSearchCriteria c) {
        SavedSearch s = new SavedSearch();
        String keyword = trimToNull(c.getQ());
        s.setKeyword(cut(keyword, SavedSearch.KEYWORD_MAX));
        BigDecimal min = nonNegative(c.getMinPrice());
        BigDecimal max = nonNegative(c.getMaxPrice());
        if (min != null && max != null && min.compareTo(max) > 0) {
            BigDecimal t = min;
            min = max;
            max = t;
        }
        s.setMinPrice(min);
        s.setMaxPrice(max);
        if (c.getConditions().size() == 1) {
            s.setCondition(c.getConditions().get(0));
        }
        s.setCity(cut(trimToNull(c.getCity()), SavedSearch.CITY_MAX));
        return s;
    }

    /** Labels of the active browse filters that a saved search cannot keep (shown after saving). */
    public static List<String> unsavedFilters(ListingSearchCriteria c) {
        List<String> out = new ArrayList<>();
        if (c.getConditions().size() > 1) {
            out.add("several conditions");
        }
        if (trimToNull(c.getSize()) != null) {
            out.add("size");
        }
        if (trimToNull(c.getColor()) != null) {
            out.add("color");
        }
        if (trimToNull(c.getBrand()) != null) {
            out.add("brand");
        }
        if (c.isIncludeUnavailable()) {
            out.add("reserved and sold items");
        }
        return out;
    }

    /** The member's saved searches, newest first. */
    public List<SavedSearchRow> list(Long userId) {
        List<SavedSearchRow> rows = new ArrayList<>();
        for (SavedSearch s : savedSearchRepository.findAllByUser(userId)) {
            rows.add(new SavedSearchRow(s));
        }
        return rows;
    }

    public long count(Long userId) {
        return savedSearchRepository.countByUserId(userId);
    }

    /** Switches the alert of one of the member's own saved searches on or off. */
    @Transactional
    public SavedSearch setNotify(Long userId, Long id, boolean notify) {
        SavedSearch s = owned(userId, id);
        s.setNotify(notify);
        return s;
    }

    /** Deletes one of the member's own saved searches; returns its name. */
    @Transactional
    public String delete(Long userId, Long id) {
        SavedSearch s = owned(userId, id);
        String name = s.getName();
        savedSearchRepository.delete(s);
        return name;
    }

    /**
     * Sends one SEARCH_MATCH notification to every member with an alert-enabled saved search that matches
     * the new listing (one per member even when several of their searches match).
     *
     * @param skipUserIds members already told about this listing (for example as followers of the seller)
     * @return ids of the members notified here
     */
    @Transactional
    public Set<Long> notifyMatches(Listing listing, Collection<Long> skipUserIds) {
        Set<Long> done = new HashSet<>();
        if (skipUserIds != null) {
            done.addAll(skipUserIds);
        }
        Set<Long> notified = new HashSet<>();
        List<SavedSearch> candidates = savedSearchRepository.findAlertCandidates(
                listing.getSeller().getId(), UserStatus.ACTIVE, listing.getPrice(), listing.getCondition());
        for (SavedSearch s : candidates) {
            User owner = s.getUser();
            if (done.contains(owner.getId()) || !s.matches(listing)) {
                continue;
            }
            done.add(owner.getId());
            notified.add(owner.getId());
            notificationService.notify(owner, NotificationType.SEARCH_MATCH,
                    "New match for \"" + s.getName() + "\": \"" + listing.getTitle() + "\" for "
                            + FollowService.euros(listing) + ".",
                    "/listings/" + listing.getId());
        }
        return notified;
    }

    private SavedSearch owned(Long userId, Long id) {
        return savedSearchRepository.findOwned(id, userId)
                .orElseThrow(() -> new NotFoundException("Saved search not found: " + id));
    }

    private static BigDecimal nonNegative(BigDecimal v) {
        return v == null || v.signum() < 0 ? null : v;
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max).trim();
    }
}
