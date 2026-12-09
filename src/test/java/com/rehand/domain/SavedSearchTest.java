package com.rehand.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Matching rules of {@link SavedSearch} (the SEARCH_MATCH alert), without Spring or a database. */
class SavedSearchTest {

    private Category home;
    private Category lighting;
    private Category clothing;
    private Listing lamp;

    @BeforeEach
    void setUp() {
        home = category(3L, null);
        lighting = category(33L, home);
        clothing = category(1L, null);
        lamp = new Listing();
        lamp.setTitle("Linen shade table lamp");
        lamp.setDescription("Small table lamp with a cream linen shade.");
        lamp.setBrand("Ikea");
        lamp.setPrice(new BigDecimal("18.00"));
        lamp.setCondition(ItemCondition.VERY_GOOD);
        lamp.setCity("Kaunas");
        lamp.setCategory(lighting);
        lamp.setStatus(ListingStatus.ACTIVE);
    }

    @Test
    void parentCategoryMatchesListingsInItsSubCategories() {
        SavedSearch s = new SavedSearch();
        s.setCategory(home);
        assertThat(s.matches(lamp)).isTrue();
        s.setCategory(clothing);
        assertThat(s.matches(lamp)).isFalse();
    }

    @Test
    void everyKeywordTermMustAppearInTitleDescriptionOrBrand() {
        SavedSearch s = new SavedSearch();
        s.setKeyword("  LINEN  ikea ");
        assertThat(s.matches(lamp)).isTrue();
        s.setKeyword("linen sofa");
        assertThat(s.matches(lamp)).isFalse();
    }

    @Test
    void onlyTheFirstThreeTermsCount() {
        SavedSearch s = new SavedSearch();
        s.setKeyword("lamp linen shade unicorn");
        assertThat(s.terms()).containsExactly("lamp", "linen", "shade");
        assertThat(s.matches(lamp)).isTrue();
    }

    @Test
    void priceRangeIsInclusive() {
        SavedSearch s = new SavedSearch();
        s.setMinPrice(new BigDecimal("18.00"));
        s.setMaxPrice(new BigDecimal("18"));
        assertThat(s.matches(lamp)).isTrue();
        s.setMaxPrice(new BigDecimal("17.99"));
        assertThat(s.matches(lamp)).isFalse();
    }

    @Test
    void conditionAndCityMustMatch() {
        SavedSearch s = new SavedSearch();
        s.setCondition(ItemCondition.VERY_GOOD);
        s.setCity("kaun");
        assertThat(s.matches(lamp)).isTrue();
        s.setCondition(ItemCondition.NEW);
        assertThat(s.matches(lamp)).isFalse();
        s.setCondition(null);
        s.setCity("Vilnius");
        assertThat(s.matches(lamp)).isFalse();
    }

    @Test
    void onlyActiveListingsMatch() {
        SavedSearch s = new SavedSearch();
        s.setKeyword("lamp");
        lamp.setStatus(ListingStatus.HIDDEN);
        assertThat(s.matches(lamp)).isFalse();
        assertThat(s.matches(null)).isFalse();
    }

    @Test
    void hasFiltersIsFalseForAnEmptySearch() {
        SavedSearch s = new SavedSearch();
        assertThat(s.hasFilters()).isFalse();
        assertThat(s.isNotify()).isTrue();
        s.setCity("Kaunas");
        assertThat(s.hasFilters()).isTrue();
    }

    private static Category category(long id, Category parent) {
        Category c = new Category();
        ReflectionTestUtils.setField(c, "id", id);
        c.setParent(parent);
        return c;
    }
}
