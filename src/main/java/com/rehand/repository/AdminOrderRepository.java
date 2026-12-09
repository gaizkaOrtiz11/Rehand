package com.rehand.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Order;

/** Statistics of the admin dashboard on {@code orders}. The JPQL entity name is PurchaseOrder. */
public interface AdminOrderRepository extends Repository<Order, Long> {

    /** Orders placed since the given time, per status, as rows of {OrderStatus, count}. */
    @Query("select o.status, count(o) from PurchaseOrder o where o.createdAt >= :since group by o.status")
    List<Object[]> countPerStatusSince(@Param("since") LocalDateTime since);

    /** Sum of the prices of orders completed since the given time (0 when there is none). */
    @Query("select coalesce(sum(o.price), 0) from PurchaseOrder o "
            + "where o.status = com.rehand.domain.OrderStatus.COMPLETED and o.completedAt >= :since")
    BigDecimal completedVolumeSince(@Param("since") LocalDateTime since);

    /** Number of orders completed since the given time (the divisor of the average sale). */
    @Query("select count(o) from PurchaseOrder o "
            + "where o.status = com.rehand.domain.OrderStatus.COMPLETED and o.completedAt >= :since")
    long countCompletedSince(@Param("since") LocalDateTime since);

    /** The newest orders with listing, seller and buyer (the Pageable only limits the rows). */
    @Query("select o from PurchaseOrder o join fetch o.listing l join fetch l.seller join fetch o.buyer "
            + "order by o.createdAt desc, o.id desc")
    List<Order> findRecent(Pageable pageable);
}
