package com.rehand.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.NotificationType;
import com.rehand.domain.Order;
import com.rehand.domain.OrderStatus;
import com.rehand.domain.Review;
import com.rehand.domain.User;
import com.rehand.dto.RatingSummary;
import com.rehand.dto.ReviewForm;
import com.rehand.dto.ReviewPanel;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.OrderRepository;
import com.rehand.repository.ReviewRepository;
import com.rehand.repository.UserRepository;

/**
 * Reviews after a COMPLETED order: the buyer rates the seller and the seller rates the buyer, each once
 * per order (also guarded by {@code UNIQUE (order_id, reviewer_id)}). The reviewee gets a NEW_REVIEW
 * notification. Read methods fetch everything the templates show (open-in-view is off).
 */
@Service
@Transactional(readOnly = true)
public class ReviewService {

    public static final int PAGE_SIZE = 10;
    public static final int LATEST_COUNT = 3;

    private final ReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public ReviewService(ReviewRepository reviewRepository,
                         OrderRepository orderRepository,
                         UserRepository userRepository,
                         NotificationService notificationService) {
        this.reviewRepository = reviewRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    /**
     * Saves the review of the other party of the order.
     *
     * @throws NotFoundException     the order does not exist or the user is not one of its parties
     * @throws BusinessRuleException not COMPLETED, already reviewed, bad rating or comment
     */
    @Transactional
    public Review leaveReview(Long userId, Long orderId, ReviewForm form) {
        Order order = orderRepository.findDetailById(orderId)
                .orElseThrow(() -> new NotFoundException("Order not found: " + orderId));
        if (!order.isParty(userId)) {
            throw new NotFoundException("Order not found: " + orderId);
        }
        User reviewer = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
        if (reviewRepository.existsByOrderIdAndReviewerId(orderId, userId)) {
            throw new BusinessRuleException("You have already reviewed this order.");
        }
        int rating = form.getRating() == null ? 0 : form.getRating();
        Review review = new Review(order, reviewer, rating, form.getComment());
        try {
            review = reviewRepository.saveAndFlush(review);
        } catch (DataIntegrityViolationException e) {
            // a double click: the unique key (order_id, reviewer_id) decides
            throw new BusinessRuleException("You have already reviewed this order.");
        }
        User reviewee = review.getReviewee();
        notificationService.notify(reviewee, NotificationType.NEW_REVIEW,
                reviewer.getUsername() + " rated you " + rating + (rating == 1 ? " star" : " stars")
                        + " for \"" + order.getListing().getTitle() + "\".",
                "/users/" + reviewee.getId() + "/reviews");
        return review;
    }

    /** The review block of the order page for this viewer. */
    public ReviewPanel panel(Order order, Long viewerId) {
        if (order == null || viewerId == null || !order.isParty(viewerId)
                || order.getStatus() != OrderStatus.COMPLETED) {
            return ReviewPanel.hidden();
        }
        Review mine = null;
        Review theirs = null;
        for (Review r : reviewRepository.findByOrder(order.getId())) {
            if (viewerId.equals(r.getReviewer().getId())) {
                mine = r;
            } else {
                theirs = r;
            }
        }
        User counterpart = order.counterpartOf(viewerId);
        return new ReviewPanel(true, mine == null, mine, theirs,
                counterpart == null ? null : counterpart.getUsername());
    }

    /** Same as {@link #panel(Order, Long)} for an order id (loads the order with its parties). */
    public ReviewPanel panel(Long orderId, Long viewerId) {
        return orderRepository.findDetailById(orderId).map(o -> panel(o, viewerId)).orElse(ReviewPanel.hidden());
    }

    /** Average and count of the reviews the member received. */
    public RatingSummary summary(Long userId) {
        long count = reviewRepository.countByRevieweeId(userId);
        return new RatingSummary(count == 0 ? null : reviewRepository.averageRating(userId), count);
    }

    /** The newest reviews the member received (seller page). */
    public List<Review> latest(Long userId, int count) {
        return reviewRepository.findReceived(userId, newestFirst(0, count)).getContent();
    }

    /** One page (0-based) of the reviews a member received. Banned members have no public page. */
    public Page<Review> received(Long userId, int pageIndex) {
        return reviewRepository.findReceived(userId, newestFirst(Math.max(pageIndex, 0), PAGE_SIZE));
    }

    /** The member whose reviews are listed; banned members are hidden like on the seller page. */
    public User requireVisibleMember(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
        if (user.isBanned()) {
            throw new NotFoundException("User not found: " + userId);
        }
        return user;
    }

    private static Pageable newestFirst(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }
}
