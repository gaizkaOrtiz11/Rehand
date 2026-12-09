package com.rehand.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Conversation;

/**
 * Buyer-seller conversations. The detail query fetches listing, seller and buyer, because open-in-view is
 * off and the thread page shows all three. The inbox list is built from the latest message of each
 * conversation, see {@link MessageRepository#findInbox}.
 */
public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    /** One conversation with listing, seller and buyer. */
    @Query("select c from Conversation c join fetch c.listing l join fetch l.seller join fetch c.buyer where c.id = :id")
    Optional<Conversation> findDetailById(@Param("id") Long id);

    /** The conversation of this buyer about this listing (there is at most one), with listing, seller and buyer. */
    @Query("select c from Conversation c join fetch c.listing l join fetch l.seller join fetch c.buyer "
            + "where l.id = :listingId and c.buyer.id = :buyerId")
    Optional<Conversation> findByListingAndBuyer(@Param("listingId") Long listingId, @Param("buyerId") Long buyerId);

    /** Only the id (the "Continue conversation" link on the listing page). */
    @Query("select c.id from Conversation c where c.listing.id = :listingId and c.buyer.id = :buyerId")
    Optional<Long> findIdByListingAndBuyer(@Param("listingId") Long listingId, @Param("buyerId") Long buyerId);
}
