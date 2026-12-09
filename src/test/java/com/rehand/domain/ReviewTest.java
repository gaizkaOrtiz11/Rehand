package com.rehand.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.exception.BusinessRuleException;

/** Rules of {@link Review}: only the two parties of a COMPLETED order, rating 1 to 5, comment up to 500. */
class ReviewTest {

    private User seller;
    private User buyer;
    private User stranger;
    private Order order;

    @BeforeEach
    void setUp() {
        seller = user(2L);
        buyer = user(3L);
        stranger = user(9L);
        Listing listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", 1014L);
        listing.setSeller(seller);
        listing.setTitle("Data structures textbook");
        order = new Order(listing, buyer, new BigDecimal("22.00"),
                new ShippingAddress("Mikel", "Gedimino pr. 9", "Vilnius", "LT-01103"), null);
        ReflectionTestUtils.setField(order, "id", 5000L);
    }

    private static User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("user" + id);
        return u;
    }

    private void complete() {
        ReflectionTestUtils.setField(order, "status", OrderStatus.COMPLETED);
    }

    @Test
    void buyerReviewsSellerAfterCompletion() {
        complete();
        Review r = new Review(order, buyer, 4, "  Well packed.  ");
        assertThat(r.getReviewee()).isSameAs(seller);
        assertThat(r.getRating()).isEqualTo(4);
        assertThat(r.getComment()).isEqualTo("Well packed.");
        assertThat(r.getReviewerRole()).isEqualTo("Buyer");
        assertThat(r.getStars()).isEqualTo("★★★★☆");
    }

    @Test
    void sellerReviewsBuyerAndBlankCommentBecomesNull() {
        complete();
        Review r = new Review(order, seller, 5, "   ");
        assertThat(r.getReviewee()).isSameAs(buyer);
        assertThat(r.getComment()).isNull();
        assertThat(r.getReviewerRole()).isEqualTo("Seller");
    }

    @Test
    void notCompletedOrderCannotBeReviewed() {
        ReflectionTestUtils.setField(order, "status", OrderStatus.DELIVERED);
        assertThatThrownBy(() -> new Review(order, buyer, 5, null)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void strangerCannotReview() {
        complete();
        assertThatThrownBy(() -> new Review(order, stranger, 5, null)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void ratingMustBeOneToFive() {
        complete();
        assertThatThrownBy(() -> new Review(order, buyer, 0, null)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> new Review(order, buyer, 6, null)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void commentIsLimitedTo500Characters() {
        complete();
        assertThat(new Review(order, buyer, 3, "x".repeat(500)).getComment()).hasSize(500);
        assertThatThrownBy(() -> new Review(order, buyer, 3, "x".repeat(501))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void starsAreClamped() {
        assertThat(Review.stars(0)).isEqualTo("☆☆☆☆☆");
        assertThat(Review.stars(9)).isEqualTo("★★★★★");
    }
}
