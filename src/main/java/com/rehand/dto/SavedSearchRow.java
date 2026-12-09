package com.rehand.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.rehand.domain.ItemCondition;
import com.rehand.domain.SavedSearch;

/** One saved search for the list page: its filters as plain values and the URL that runs it. */
public class SavedSearchRow {

    private final Long id;
    private final String name;
    private final String keyword;
    private final String categoryName;
    private final BigDecimal minPrice;
    private final BigDecimal maxPrice;
    private final ItemCondition condition;
    private final String city;
    private final boolean notify;
    private final LocalDateTime createdAt;
    private final String runUrl;

    public SavedSearchRow(SavedSearch s) {
        this.id = s.getId();
        this.name = s.getName();
        this.keyword = s.getKeyword();
        this.categoryName = s.getCategory() == null ? null : s.getCategory().getName();
        this.minPrice = s.getMinPrice();
        this.maxPrice = s.getMaxPrice();
        this.condition = s.getCondition();
        this.city = s.getCity();
        this.notify = s.isNotify();
        this.createdAt = s.getCreatedAt();
        this.runUrl = runUrl(s);
    }

    /** {@code /listings?...} with the stored filters, built with the browse page's own query-string code. */
    public static String runUrl(SavedSearch s) {
        ListingSearchCriteria c = new ListingSearchCriteria();
        c.setQ(s.getKeyword());
        c.setCategory(s.getCategory() == null ? null : s.getCategory().getSlug());
        c.setMinPrice(s.getMinPrice());
        c.setMaxPrice(s.getMaxPrice());
        if (s.getCondition() != null) {
            List<ItemCondition> conditions = new ArrayList<>();
            conditions.add(s.getCondition());
            c.setConditions(conditions);
        }
        c.setCity(s.getCity());
        return ListingSearchCriteria.listingsUrl(c.queryString(null, null));
    }

    /** "€10.00 to €50.00", "From €10.00", "Up to €50.00" or null. */
    public String getPriceLabel() {
        if (minPrice != null && maxPrice != null) {
            return "€" + minPrice.toPlainString() + " to €" + maxPrice.toPlainString();
        }
        if (minPrice != null) {
            return "From €" + minPrice.toPlainString();
        }
        if (maxPrice != null) {
            return "Up to €" + maxPrice.toPlainString();
        }
        return null;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getKeyword() {
        return keyword;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    public ItemCondition getCondition() {
        return condition;
    }

    public String getCity() {
        return city;
    }

    public boolean isNotify() {
        return notify;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getRunUrl() {
        return runUrl;
    }
}
