package com.rehand.domain;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

/**
 * A listing saved by a member (table {@code favorites}). The primary key is the pair
 * (user_id, listing_id), so a member can save a listing only once.
 */
@Entity
@Table(name = "favorites")
public class Favorite implements Persistable<Favorite.Key> {

    @EmbeddedId
    private Key id;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @MapsId("listingId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * The id is assigned by the constructor, so Spring Data cannot tell a new row from a stored one by
     * looking at it: without this flag save() would call merge (an extra SELECT) instead of persist.
     */
    @Transient
    private boolean isNew = true;

    protected Favorite() {
        // required by JPA
    }

    public Favorite(User user, Listing listing) {
        this.user = Objects.requireNonNull(user, "user");
        this.listing = Objects.requireNonNull(listing, "listing");
        this.id = new Key(user.getId(), listing.getId());
        this.createdAt = LocalDateTime.now();
    }

    @Override
    public Key getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        this.isNew = false;
    }

    public User getUser() {
        return user;
    }

    public Listing getListing() {
        return listing;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Favorite other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    /** Composite primary key (user_id, listing_id). */
    @Embeddable
    public static class Key implements Serializable {

        private static final long serialVersionUID = 1L;

        @Column(name = "user_id", nullable = false)
        private Long userId;

        @Column(name = "listing_id", nullable = false)
        private Long listingId;

        protected Key() {
            // required by JPA
        }

        public Key(Long userId, Long listingId) {
            this.userId = userId;
            this.listingId = listingId;
        }

        public Long getUserId() {
            return userId;
        }

        public Long getListingId() {
            return listingId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Key other)) {
                return false;
            }
            return Objects.equals(userId, other.userId) && Objects.equals(listingId, other.listingId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, listingId);
        }
    }
}
