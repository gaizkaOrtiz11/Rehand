package com.rehand.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.rehand.exception.BusinessRuleException;

/**
 * A rating left after a COMPLETED order (table {@code reviews}). The buyer reviews the seller and the
 * seller reviews the buyer, each once per order ({@code UNIQUE (order_id, reviewer_id)}). The reviewee is
 * always the other party of the order, so it is derived here and never taken from a form.
 *
 * {@code rating} is a TINYINT column (1 to 5, CHECK in schema.sql); the comment column allows 1000
 * characters but the app accepts at most {@link #COMMENT_MAX}.
 */
@Entity
@Table(name = "reviews")
public class Review {

    public static final int RATING_MIN = 1;
    public static final int RATING_MAX = 5;
    public static final int COMMENT_MAX = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false)
    private User reviewer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewee_id", nullable = false)
    private User reviewee;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "rating", nullable = false)
    private int rating;

    @Column(name = "comment", length = 1000)
    private String comment;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Review() {
        // required by JPA
    }

    /**
     * A new review of the other party of the order.
     *
     * @throws BusinessRuleException the order is not COMPLETED, the reviewer is not a party,
     *                               the rating is not 1 to 5 or the comment is too long
     */
    public Review(Order order, User reviewer, int rating, String comment) {
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(reviewer, "reviewer");
        if (!order.canBeReviewedBy(reviewer)) {
            throw new BusinessRuleException("You can review the other party once the order is completed.");
        }
        if (rating < RATING_MIN || rating > RATING_MAX) {
            throw new BusinessRuleException("Choose a rating from 1 to 5 stars.");
        }
        String text = comment == null ? null : comment.trim();
        if (text != null && text.isEmpty()) {
            text = null;
        }
        if (text != null && text.length() > COMMENT_MAX) {
            throw new BusinessRuleException("The comment can be at most " + COMMENT_MAX + " characters.");
        }
        this.order = order;
        this.reviewer = reviewer;
        this.reviewee = order.counterpartOf(reviewer.getId());
        this.rating = rating;
        this.comment = text;
        this.createdAt = LocalDateTime.now();
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /** "Buyer" when the reviewer bought the item, "Seller" when they sold it. */
    public String getReviewerRole() {
        return order != null && reviewer != null && order.isBuyer(reviewer.getId()) ? "Buyer" : "Seller";
    }

    /** Five characters: filled stars for the rating, empty stars for the rest. */
    public String getStars() {
        return stars(rating);
    }

    /** Text stars for a rating, for example 4 gives four filled and one empty star. */
    public static String stars(int rating) {
        int r = Math.max(0, Math.min(RATING_MAX, rating));
        return "★".repeat(r) + "☆".repeat(RATING_MAX - r);
    }

    public Long getId() {
        return id;
    }

    public Order getOrder() {
        return order;
    }

    public User getReviewer() {
        return reviewer;
    }

    public User getReviewee() {
        return reviewee;
    }

    public int getRating() {
        return rating;
    }

    public String getComment() {
        return comment;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Review other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
