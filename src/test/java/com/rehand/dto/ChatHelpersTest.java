package com.rehand.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** Labels and filters of the chat pages: {@link ChatTime} and {@link InboxFilter}. */
class ChatHelpersTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

    @Test
    void inboxTimeShowsClockTodayAndDatesBefore() {
        assertThat(ChatTime.when(LocalDateTime.of(2026, 12, 6, 9, 5), TODAY)).isEqualTo("09:05");
        assertThat(ChatTime.when(LocalDateTime.of(2026, 12, 5, 23, 0), TODAY)).isEqualTo("Yesterday");
        assertThat(ChatTime.when(LocalDateTime.of(2026, 11, 2, 8, 0), TODAY)).isEqualTo("2 Nov");
        assertThat(ChatTime.when(LocalDateTime.of(2025, 11, 2, 8, 0), TODAY)).isEqualTo("2 Nov 2025");
        assertThat(ChatTime.when(null, TODAY)).isEmpty();
    }

    @Test
    void dayDividerUsesWeekdaysForTheLastWeek() {
        assertThat(ChatTime.dayLabel(TODAY, TODAY)).isEqualTo("Today");
        assertThat(ChatTime.dayLabel(TODAY.minusDays(1), TODAY)).isEqualTo("Yesterday");
        assertThat(ChatTime.dayLabel(TODAY.minusDays(3), TODAY)).isEqualTo("Thursday 3 Dec");
        assertThat(ChatTime.dayLabel(TODAY.minusDays(30), TODAY)).isEqualTo("6 Nov");
    }

    @Test
    void snippetIsOneLineAndCutAtAWord() {
        assertThat(ChatTime.snippet("Hi\n\nthere   you", 90)).isEqualTo("Hi there you");
        assertThat(ChatTime.snippet("alpha beta gamma delta", 12)).isEqualTo("alpha beta...");
        assertThat(ChatTime.snippet(null, 10)).isEmpty();
    }

    @Test
    void inboxFilterParsesUnknownValuesAsAll() {
        assertThat(InboxFilter.parse("unread")).isEqualTo(InboxFilter.UNREAD);
        assertThat(InboxFilter.parse(" Selling ")).isEqualTo(InboxFilter.SELLING);
        assertThat(InboxFilter.parse("nope")).isEqualTo(InboxFilter.ALL);
        assertThat(InboxFilter.parse(null)).isEqualTo(InboxFilter.ALL);
        assertThat(InboxFilter.UNREAD.isUnreadOnly()).isTrue();
        assertThat(InboxFilter.BUYING.getRole()).isEqualTo(1);
        assertThat(InboxFilter.SELLING.getParam()).isEqualTo("selling");
    }

    @Test
    void messageFormTrimsTheBody() {
        MessageForm form = new MessageForm();
        form.setBody("  hello \n");
        assertThat(form.getBody()).isEqualTo("hello");
    }
}
