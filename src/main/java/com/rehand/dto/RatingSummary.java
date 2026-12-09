package com.rehand.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.rehand.domain.Review;

/** Average rating (one decimal) and number of reviews a member received. */
public class RatingSummary {

    private final BigDecimal average;
    private final long count;

    public RatingSummary(Double average, long count) {
        this.count = count;
        this.average = count == 0 || average == null
                ? BigDecimal.ZERO.setScale(1)
                : BigDecimal.valueOf(average).setScale(1, RoundingMode.HALF_UP);
    }

    /** For example 4.5; 0.0 when there is no review. */
    public BigDecimal getAverage() {
        return average;
    }

    public long getCount() {
        return count;
    }

    public boolean isEmpty() {
        return count == 0;
    }

    /** The average rounded to whole stars, as text stars (for a compact visual next to the number). */
    public String getStars() {
        return Review.stars(average.setScale(0, RoundingMode.HALF_UP).intValue());
    }

    /** "1 review" or "N reviews". */
    public String getCountLabel() {
        return count == 1 ? "1 review" : count + " reviews";
    }
}
