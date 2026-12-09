package com.rehand.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Which requests skip the header counters. */
class NavCountsAdviceTest {

    @Test
    void apiAndFetchRequestsSkipTheCounts() {
        assertThat(NavCountsAdvice.skip("/api/search/suggest", null)).isTrue();
        assertThat(NavCountsAdvice.skip("/api", null)).isTrue();
        assertThat(NavCountsAdvice.skip("/listings/3/favorite", "fetch")).isTrue();
    }

    @Test
    void pagesGetTheCounts() {
        assertThat(NavCountsAdvice.skip("/notifications", null)).isFalse();
        assertThat(NavCountsAdvice.skip("/apiary", "")).isFalse();
        assertThat(NavCountsAdvice.skip("/", null)).isFalse();
    }

    @Test
    void unreadFilterParsing() {
        assertThat(NotificationController.isUnread("unread")).isTrue();
        assertThat(NotificationController.isUnread(" UNREAD ")).isTrue();
        assertThat(NotificationController.isUnread("all")).isFalse();
        assertThat(NotificationController.isUnread(null)).isFalse();
    }
}
