package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Listing;
import com.rehand.domain.NotificationType;
import com.rehand.domain.Order;
import com.rehand.domain.OrderStatus;
import com.rehand.domain.Review;
import com.rehand.domain.ShippingAddress;
import com.rehand.domain.User;
import com.rehand.dto.ReviewForm;
import com.rehand.dto.ReviewPanel;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.OrderRepository;
import com.rehand.repository.ReviewRepository;
import com.rehand.repository.UserRepository;

/** Plain JUnit and Mockito: the review rules of {@link ReviewService}. */
class ReviewServiceTest {

    private static final long SELLER_ID = 3L;
    private static final long BUYER_ID = 2L;
    private static final long STRANGER_ID = 9L;
    private static final long ORDER_ID = 5000L;

    private ReviewRepository reviews;
    private OrderRepository orders;
    private UserRepository users;
    private NotificationService notifications;
    private ReviewService service;
    private User seller;
    private User buyer;
    private Order order;

    @BeforeEach
    void setUp() {
        reviews = mock(ReviewRepository.class);
        orders = mock(OrderRepository.class);
        users = mock(UserRepository.class);
        notifications = mock(NotificationService.class);
        service = new ReviewService(reviews, orders, users, notifications);

        seller = user(SELLER_ID, "mikel_b");
        buyer = user(BUYER_ID, "ausra_k");
        user(STRANGER_ID, "someone");
        Listing listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", 1014L);
        listing.setSeller(seller);
        listing.setTitle("Data structures textbook");
        order = new Order(listing, buyer, new BigDecimal("22.00"),
                new ShippingAddress("Ausra", "Laisves al. 53", "Kaunas", "LT-44309"), null);
        ReflectionTestUtils.setField(order, "id", ORDER_ID);
        ReflectionTestUtils.setField(order, "status", OrderStatus.COMPLETED);
        when(orders.findDetailById(ORDER_ID)).thenReturn(Optional.of(order));
        when(reviews.saveAndFlush(any(Review.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private User user(long id, String name) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername(name);
        when(users.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private static ReviewForm form(Integer rating, String comment) {
        ReviewForm f = new ReviewForm();
        f.setRating(rating);
        f.setComment(comment);
        return f;
    }

    @Test
    void buyerReviewsSellerAndSellerIsNotified() {
        Review r = service.leaveReview(BUYER_ID, ORDER_ID, form(5, "Great"));
        assertThat(r.getReviewee()).isSameAs(seller);
        verify(notifications).notify(eq(seller), eq(NotificationType.NEW_REVIEW), anyString(), eq("/users/3/reviews"));
    }

    @Test
    void secondReviewOfSameOrderIsRefused() {
        when(reviews.existsByOrderIdAndReviewerId(ORDER_ID, BUYER_ID)).thenReturn(true);
        assertThatThrownBy(() -> service.leaveReview(BUYER_ID, ORDER_ID, form(5, null)))
                .isInstanceOf(BusinessRuleException.class);
        verify(reviews, never()).saveAndFlush(any(Review.class));
    }

    @Test
    void strangerGetsNotFound() {
        assertThatThrownBy(() -> service.leaveReview(STRANGER_ID, ORDER_ID, form(5, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void orderMustBeCompleted() {
        ReflectionTestUtils.setField(order, "status", OrderStatus.DELIVERED);
        assertThatThrownBy(() -> service.leaveReview(BUYER_ID, ORDER_ID, form(4, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void panelShowsFormUntilTheViewerHasReviewed() {
        when(reviews.findByOrder(ORDER_ID)).thenReturn(List.of());
        ReviewPanel empty = service.panel(order, BUYER_ID);
        assertThat(empty.isVisible()).isTrue();
        assertThat(empty.isCanReview()).isTrue();
        assertThat(empty.getCounterpartName()).isEqualTo("mikel_b");

        Review mine = new Review(order, buyer, 4, null);
        when(reviews.findByOrder(ORDER_ID)).thenReturn(List.of(mine));
        ReviewPanel done = service.panel(order, BUYER_ID);
        assertThat(done.isCanReview()).isFalse();
        assertThat(done.getMine()).isSameAs(mine);
        assertThat(service.panel(order, SELLER_ID).getTheirs()).isSameAs(mine);
    }

    @Test
    void panelIsHiddenForStrangersAndOpenOrders() {
        assertThat(service.panel(order, STRANGER_ID).isVisible()).isFalse();
        ReflectionTestUtils.setField(order, "status", OrderStatus.SHIPPED);
        assertThat(service.panel(order, BUYER_ID).isVisible()).isFalse();
    }

    @Test
    void summaryWithoutReviewsIsEmpty() {
        when(reviews.countByRevieweeId(SELLER_ID)).thenReturn(0L);
        assertThat(service.summary(SELLER_ID).isEmpty()).isTrue();
        when(reviews.countByRevieweeId(SELLER_ID)).thenReturn(2L);
        when(reviews.averageRating(SELLER_ID)).thenReturn(4.5);
        assertThat(service.summary(SELLER_ID).getAverage()).isEqualByComparingTo(new BigDecimal("4.5"));
    }
}
