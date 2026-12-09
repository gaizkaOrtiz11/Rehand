package com.rehand.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Component;

import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.Offer;
import com.rehand.domain.OfferStatus;
import com.rehand.domain.OrderStatus;

/**
 * The database work of {@link AccountDeletionService}, kept apart so the rules can be unit tested with a mock.
 * JPQL for the mapped entities; native SQL for tables whose entities belong to other steps (follows, favorites,
 * saved searches, reviews, messages, reports), so this class only depends on schema.sql.
 * Every method must run inside the caller's transaction.
 */
@Component
public class AccountDeletionQueries {

    /** Orders that still move money or goods: the account must wait until they are finished. */
    static final EnumSet<OrderStatus> OPEN_ORDER = EnumSet.of(OrderStatus.PAID, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    @PersistenceContext
    private EntityManager em;

    /** The user's listings that are not REMOVED, locked (SELECT ... FOR UPDATE) so nobody can buy them meanwhile. */
    public List<Listing> lockOwnListings(Long userId) {
        return em.createQuery("select l from Listing l where l.seller.id = :userId and l.status <> :removed order by l.id",
                        Listing.class)
                .setParameter("userId", userId)
                .setParameter("removed", ListingStatus.REMOVED)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    /** Orders in PAID, SHIPPED or DELIVERED where the user is the buyer or the seller. */
    public long countOpenOrders(Long userId) {
        return em.createQuery("select count(o) from PurchaseOrder o where (o.buyer.id = :userId "
                        + "or o.listing.seller.id = :userId) and o.status in :statuses", Long.class)
                .setParameter("userId", userId)
                .setParameter("statuses", OPEN_ORDER)
                .getSingleResult();
    }

    /** ACCEPTED offers still inside their checkout window and not yet turned into an order, as buyer or seller. */
    public long countOpenAcceptedOffers(Long userId, LocalDateTime now) {
        return em.createQuery("select count(o) from Offer o where (o.buyer.id = :userId or o.listing.seller.id = :userId) "
                        + "and o.status = :accepted and o.expiresAt > :now "
                        + "and not exists (select po.id from PurchaseOrder po where po.offerId = o.id)", Long.class)
                .setParameter("userId", userId)
                .setParameter("accepted", OfferStatus.ACCEPTED)
                .setParameter("now", now)
                .getSingleResult();
    }

    /** PENDING offers where the user is the buyer or the seller, locked; listing, seller and buyer load lazily. */
    public List<Offer> lockPendingOffers(Long userId) {
        return em.createQuery("select o from Offer o where (o.buyer.id = :userId or o.listing.seller.id = :userId) "
                        + "and o.status = :pending order by o.id", Offer.class)
                .setParameter("userId", userId)
                .setParameter("pending", OfferStatus.PENDING)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
    }

    /**
     * True when other members' records point at the account or its listings: an order (any status), a review,
     * a chat message, a report. Then the account is anonymised instead of deleted, so their history stays whole
     * (orders and reports also have RESTRICT foreign keys that would block the delete).
     */
    public boolean hasSharedHistory(Long userId) {
        String sql = "SELECT "
                + "(SELECT COUNT(*) FROM orders o JOIN listings l ON l.id = o.listing_id WHERE o.buyer_id = :id OR l.seller_id = :id)"
                + " + (SELECT COUNT(*) FROM reviews r WHERE r.reviewer_id = :id OR r.reviewee_id = :id)"
                + " + (SELECT COUNT(*) FROM messages m JOIN conversations c ON c.id = m.conversation_id"
                + "    JOIN listings l ON l.id = c.listing_id WHERE m.sender_id = :id OR c.buyer_id = :id OR l.seller_id = :id)"
                + " + (SELECT COUNT(*) FROM reports p WHERE p.reporter_id = :id OR p.reported_user_id = :id"
                + "    OR p.listing_id IN (SELECT l.id FROM listings l WHERE l.seller_id = :id))";
        Number total = (Number) em.createNativeQuery(sql).setParameter("id", userId).getSingleResult();
        return total.longValue() > 0;
    }

    /** Stored photo paths of every listing of the user (deleted from disk after a hard delete). */
    public List<String> photoPaths(Long userId) {
        return em.createQuery("select p.filePath from ListingPhoto p where p.listing.seller.id = :userId", String.class)
                .setParameter("userId", userId)
                .getResultList();
    }

    /** follows has RESTRICT foreign keys (see schema.sql): its rows must go before the user row. */
    public int deleteFollows(Long userId) {
        return em.createNativeQuery("DELETE FROM follows WHERE follower_id = :id OR followed_id = :id")
                .setParameter("id", userId)
                .executeUpdate();
    }

    /** Private rows nobody else needs: favorites, saved searches and the user's own notifications. */
    public void deletePrivateRows(Long userId) {
        for (String table : List.of("favorites", "saved_searches", "notifications")) {
            em.createNativeQuery("DELETE FROM " + table + " WHERE user_id = :id")
                    .setParameter("id", userId)
                    .executeUpdate();
        }
    }

    /**
     * Deletes the user row; the database cascades to wallet and ledger, listings and photos, offers,
     * conversations, favorites, saved searches and notifications. Pending changes are flushed first and the
     * persistence context is cleared afterwards, so nothing tries to update a deleted row at commit.
     */
    public void deleteUserRow(Long userId) {
        em.flush();
        em.createNativeQuery("DELETE FROM users WHERE id = :id")
                .setParameter("id", userId)
                .executeUpdate();
        em.clear();
    }
}
