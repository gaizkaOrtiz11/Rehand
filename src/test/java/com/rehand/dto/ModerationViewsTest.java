package com.rehand.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** RatingSummary, StatusBar and AdminCategoryRow helpers used by the step 8 templates. */
class ModerationViewsTest {

    @Test
    void ratingSummaryRoundsToOneDecimal() {
        RatingSummary s = new RatingSummary(4.25, 4);
        assertThat(s.getAverage()).isEqualByComparingTo(new BigDecimal("4.3"));
        assertThat(s.getCountLabel()).isEqualTo("4 reviews");
        assertThat(s.isEmpty()).isFalse();
        assertThat(new RatingSummary(null, 0).isEmpty()).isTrue();
        assertThat(new RatingSummary(5.0, 1).getCountLabel()).isEqualTo("1 review");
    }

    @Test
    void statusBarWidthIsRoundedToFivePercent() {
        assertThat(new StatusBar("PAID", 1, 3).getWidthClass()).isEqualTo("bar--w35");
        assertThat(new StatusBar("PAID", 3, 3).getWidthClass()).isEqualTo("bar--w100");
        assertThat(new StatusBar("PAID", 0, 3).getWidthClass()).isEqualTo("bar--w0");
        assertThat(new StatusBar("PAID", 1, 1000).getWidthClass()).isEqualTo("bar--w5");
        assertThat(new StatusBar("PAID", 0, 0).getWidthClass()).isEqualTo("bar--w0");
    }

    @Test
    void categoryRowDeletableOnlyWhenEmpty() {
        assertThat(new AdminCategoryRow(1L, "Shoes", "shoes", 1, 1, 1L, 0, 0).isDeletable()).isTrue();
        assertThat(new AdminCategoryRow(1L, "Shoes", "shoes", 1, 1, 1L, 2, 0).isDeletable()).isFalse();
        assertThat(new AdminCategoryRow(1L, "Shoes", "shoes", 1, 1, 1L, 0, 1).isDeletable()).isFalse();
        assertThat(new AdminCategoryRow(1L, "Boots", "boots", 1, 2, 13L, 0, 0).isCanHaveChildren()).isFalse();
    }
}
