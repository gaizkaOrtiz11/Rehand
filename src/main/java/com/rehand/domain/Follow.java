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
 * A member following a seller (table {@code follows}). The primary key is the pair
 * (follower_id, followed_id); the database also refuses a member following themselves
 * ({@code chk_follows_not_self}), and so does the constructor.
 */
@Entity
@Table(name = "follows")
public class Follow implements Persistable<Follow.Key> {

    @EmbeddedId
    private Key id;

    @MapsId("followerId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "follower_id", nullable = false)
    private User follower;

    @MapsId("followedId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "followed_id", nullable = false)
    private User followed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * The id is assigned by the constructor, so Spring Data cannot tell a new row from a stored one by
     * looking at it: without this flag save() would call merge (an extra SELECT) instead of persist.
     */
    @Transient
    private boolean isNew = true;

    protected Follow() {
        // required by JPA
    }

    /** @throws IllegalArgumentException when follower and followed are the same member */
    public Follow(User follower, User followed) {
        this.follower = Objects.requireNonNull(follower, "follower");
        this.followed = Objects.requireNonNull(followed, "followed");
        if (Objects.equals(follower.getId(), followed.getId())) {
            throw new IllegalArgumentException("A member cannot follow themselves.");
        }
        this.id = new Key(follower.getId(), followed.getId());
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

    public User getFollower() {
        return follower;
    }

    public User getFollowed() {
        return followed;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Follow other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    /** Composite primary key (follower_id, followed_id). */
    @Embeddable
    public static class Key implements Serializable {

        private static final long serialVersionUID = 1L;

        @Column(name = "follower_id", nullable = false)
        private Long followerId;

        @Column(name = "followed_id", nullable = false)
        private Long followedId;

        protected Key() {
            // required by JPA
        }

        public Key(Long followerId, Long followedId) {
            this.followerId = followerId;
            this.followedId = followedId;
        }

        public Long getFollowerId() {
            return followerId;
        }

        public Long getFollowedId() {
            return followedId;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Key other)) {
                return false;
            }
            return Objects.equals(followerId, other.followerId) && Objects.equals(followedId, other.followedId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(followerId, followedId);
        }
    }
}
