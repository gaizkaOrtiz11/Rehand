package com.rehand.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A stored set of search filters (table {@code saved_searches}). The columns are a subset of the
 * browse filters: keyword, category (includes its sub-categories), price range, one condition and city.
 * With {@code notify} on, the owner gets a SEARCH_MATCH notification when a new listing matches.
 */
@Entity
@Table(name = "saved_searches")
public class SavedSearch {

    /** Longest name accepted by the form (the column holds 80). */
    public static final int NAME_MAX = 60;
    /** Most saved searches one member can keep. */
    public static final int MAX_PER_USER = 20;
    public static final int KEYWORD_MAX = 120;
    public static final int CITY_MAX = 80;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "keyword", length = 120)
    private String keyword;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    @Column(name = "min_price", precision = 10, scale = 2)
    private BigDecimal minPrice;

    @Column(name = "max_price", precision = 10, scale = 2)
    private BigDecimal maxPrice;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "item_condition", length = 20)
    private ItemCondition condition;

    @Column(name = "city", length = 80)
    private String city;

    @Column(name = "notify", nullable = false)
    private boolean notify = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public SavedSearch() {
        this.createdAt = LocalDateTime.now();
    }

    // ------------------------------------------------------------ rules

    /** True when the search has at least one filter (a search without filters would match every listing). */
    public boolean hasFilters() {
        return keyword != null || category != null || minPrice != null || maxPrice != null
                || condition != null || city != null;
    }

    /** At most three lower-case keyword terms, the same way the browse page splits its search box. */
    public List<String> terms() {
        List<String> terms = new ArrayList<>();
        if (keyword == null || keyword.isBlank()) {
            return terms;
        }
        for (String word : keyword.trim().toLowerCase(Locale.ROOT).split("\\s+")) {
            if (!word.isEmpty() && terms.size() < 3) {
                terms.add(word);
            }
        }
        return terms;
    }

    /**
     * Same rules as the browse search: every term in title, description or brand, the category or one of
     * its sub-categories, price inside the range, the condition and the city (contains, case-insensitive).
     * Only ACTIVE listings match.
     */
    public boolean matches(Listing listing) {
        if (listing == null || listing.getStatus() != ListingStatus.ACTIVE) {
            return false;
        }
        BigDecimal price = listing.getPrice();
        if (minPrice != null && (price == null || price.compareTo(minPrice) < 0)) {
            return false;
        }
        if (maxPrice != null && (price == null || price.compareTo(maxPrice) > 0)) {
            return false;
        }
        if (condition != null && condition != listing.getCondition()) {
            return false;
        }
        if (city != null && !lower(listing.getCity()).contains(city.trim().toLowerCase(Locale.ROOT))) {
            return false;
        }
        if (category != null && !inCategory(listing.getCategory(), category.getId())) {
            return false;
        }
        String text = lower(listing.getTitle()) + "\n" + lower(listing.getDescription()) + "\n" + lower(listing.getBrand());
        for (String term : terms()) {
            if (!text.contains(term)) {
                return false;
            }
        }
        return true;
    }

    private static boolean inCategory(Category c, Long wanted) {
        for (Category n = c; n != null; n = n.getParent()) {
            if (Objects.equals(n.getId(), wanted)) {
                return true;
            }
        }
        return false;
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------ getters and setters

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public void setMinPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }

    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    public void setMaxPrice(BigDecimal maxPrice) {
        this.maxPrice = maxPrice;
    }

    public ItemCondition getCondition() {
        return condition;
    }

    public void setCondition(ItemCondition condition) {
        this.condition = condition;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public boolean isNotify() {
        return notify;
    }

    public void setNotify(boolean notify) {
        this.notify = notify;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SavedSearch other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
