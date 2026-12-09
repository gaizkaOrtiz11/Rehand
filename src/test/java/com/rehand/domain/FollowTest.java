package com.rehand.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** {@link Follow} and {@link Favorite}: composite keys and the no-self-follow rule. */
class FollowTest {

    @Test
    void aMemberCannotFollowThemselves() {
        User a = user(2L);
        User sameAgain = user(2L);
        assertThatThrownBy(() -> new Follow(a, sameAgain)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void followKeyIsThePairOfIds() {
        Follow f = new Follow(user(2L), user(3L));
        assertThat(f.getId()).isEqualTo(new Follow.Key(2L, 3L));
        assertThat(f.getId()).isNotEqualTo(new Follow.Key(3L, 2L));
        assertThat(f.getCreatedAt()).isNotNull();
    }

    @Test
    void favoriteKeyIsThePairOfIds() {
        Listing listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", 1000L);
        Favorite f = new Favorite(user(3L), listing);
        assertThat(f.getId()).isEqualTo(new Favorite.Key(3L, 1000L));
        assertThat(f.getId().hashCode()).isEqualTo(new Favorite.Key(3L, 1000L).hashCode());
    }

    private static User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }
}
