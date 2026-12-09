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

/**
 * One chat between a buyer and the seller about one listing (table {@code conversations}).
 * There is at most one conversation per listing and buyer (unique key {@code uk_conversations_listing_buyer}).
 * The seller is not stored: it is always the owner of the listing.
 */
@Entity
@Table(name = "conversations")
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "buyer_id", nullable = false)
    private User buyer;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Conversation() {
        // required by JPA
    }

    public Conversation(Listing listing, User buyer, LocalDateTime now) {
        this.listing = Objects.requireNonNull(listing, "listing");
        this.buyer = Objects.requireNonNull(buyer, "buyer");
        this.createdAt = now == null ? LocalDateTime.now() : now;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ------------------------------------------------------------ roles

    public User getSeller() {
        return listing == null ? null : listing.getSeller();
    }

    public boolean isBuyer(Long userId) {
        return userId != null && buyer != null && userId.equals(buyer.getId());
    }

    public boolean isSeller(Long userId) {
        return userId != null && listing != null && listing.isOwnedBy(userId);
    }

    /** True for the buyer and the seller, the only members who may read and write here. */
    public boolean isParty(Long userId) {
        return isBuyer(userId) || isSeller(userId);
    }

    /** The other member: the seller for the buyer, the buyer for the seller, null for anyone else. */
    public User counterpartOf(Long userId) {
        if (isBuyer(userId)) {
            return getSeller();
        }
        return isSeller(userId) ? buyer : null;
    }

    // ------------------------------------------------------------ getters

    public Long getId() {
        return id;
    }

    public Listing getListing() {
        return listing;
    }

    public User getBuyer() {
        return buyer;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Conversation other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
