package com.rehand.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Review;

/**
 * Reviews. The list queries fetch the reviewer and the order with its listing (open-in-view is off),
 * so the review pages never touch a lazy association outside the transaction.
 */
public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByOrderIdAndReviewerId(Long orderId, Long reviewerId);

    /** Both reviews of an order (zero, one or two), with reviewer and reviewee. */
    @Query("select r from Review r join fetch r.reviewer join fetch r.reviewee where r.order.id = :orderId")
    List<Review> findByOrder(@Param("orderId") Long orderId);

    /** Reviews a member received, newest first (the Pageable carries the sort). */
    @Query(value = "select r from Review r join fetch r.reviewer join fetch r.order o join fetch o.listing join fetch o.buyer "
            + "where r.reviewee.id = :userId",
            countQuery = "select count(r) from Review r where r.reviewee.id = :userId")
    Page<Review> findReceived(@Param("userId") Long userId, Pageable pageable);

    /** Average rating a member received, or null when there is no review. */
    @Query("select avg(r.rating) from Review r where r.reviewee.id = :userId")
    Double averageRating(@Param("userId") Long userId);

    long countByRevieweeId(Long revieweeId);

    Optional<Review> findByOrderIdAndReviewerId(Long orderId, Long reviewerId);
}
