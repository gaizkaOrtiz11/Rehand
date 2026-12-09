package com.rehand.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.rehand.domain.NotificationType;

/** Safe links, relative times and icons of the notifications page. */
class NotificationRowTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 6, 12, 0);

    @Test
    void onlyLocalPathsAreKeptAsLinks() {
        assertThat(NotificationRow.safeLink("/orders/12")).isEqualTo("/orders/12");
        assertThat(NotificationRow.safeLink(" /listings/3?x=1 ")).isEqualTo("/listings/3?x=1");
        assertThat(NotificationRow.safeLink("//evil.example/x")).isNull();
        assertThat(NotificationRow.safeLink("https://evil.example")).isNull();
        assertThat(NotificationRow.safeLink("/\\evil.example")).isNull();
        assertThat(NotificationRow.safeLink("javascript:alert(1)")).isNull();
        assertThat(NotificationRow.safeLink("/a b")).isNull();
        assertThat(NotificationRow.safeLink(null)).isNull();
    }

    @Test
    void relativeTimes() {
        assertThat(NotificationRow.relative(NOW.minusSeconds(20), NOW)).isEqualTo("just now");
        assertThat(NotificationRow.relative(NOW.minusMinutes(12), NOW)).isEqualTo("12 min ago");
        assertThat(NotificationRow.relative(NOW.minusHours(3), NOW)).isEqualTo("3 h ago");
        assertThat(NotificationRow.relative(NOW.minusHours(30), NOW)).isEqualTo("yesterday");
        assertThat(NotificationRow.relative(NOW.minusDays(4), NOW)).isEqualTo("4 days ago");
        assertThat(NotificationRow.relative(NOW.minusDays(20), NOW)).isEqualTo("16 Nov 2026");
    }

    @Test
    void iconPerTypeGroup() {
        assertThat(row(NotificationType.OFFER_ANSWERED).getIcon()).isEqualTo("offer");
        assertThat(row(NotificationType.ITEM_SOLD).getIcon()).isEqualTo("order");
        assertThat(row(NotificationType.SELLER_POSTED).getIcon()).isEqualTo("seller");
        assertThat(row(NotificationType.SEARCH_MATCH).getIcon()).isEqualTo("search");
        assertThat(row(null).getIcon()).isEqualTo("bell");
    }

    private static NotificationRow row(NotificationType type) {
        return new NotificationRow(1L, type, "Text", "/x", false, NOW, NOW);
    }
}
