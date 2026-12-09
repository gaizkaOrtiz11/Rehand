package com.rehand.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.exception.BusinessRuleException;

/** The chat rules on {@link Message} and {@link Conversation}: body cleaning, roles and the read state. */
class MessageTest {

    private static User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("user" + id);
        return u;
    }

    private static Conversation conversation(User seller, User buyer) {
        Listing listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", 1000L);
        listing.setSeller(seller);
        return new Conversation(listing, buyer, LocalDateTime.now());
    }

    @Test
    void bodyIsTrimmedAndLineBreaksAreNormalised() {
        assertThat(Message.cleanBody("  Hello\r\nthere  ")).isEqualTo("Hello\nthere");
        assertThat(Message.cleanBody("a\r\rb")).isEqualTo("a\n\nb");
        assertThat(Message.cleanBody("a\n\n\n\n\nb")).isEqualTo("a\n\nb");
    }

    @Test
    void blankOrMissingBodyIsRefused() {
        assertThatThrownBy(() -> Message.cleanBody(null)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> Message.cleanBody(" \n\t ")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void bodyMayHaveAThousandCharactersButNotMore() {
        assertThat(Message.cleanBody("x".repeat(Message.BODY_MAX))).hasSize(Message.BODY_MAX);
        assertThat(Message.cleanBody("  " + "x".repeat(Message.BODY_MAX) + "  ")).hasSize(Message.BODY_MAX);
        assertThatThrownBy(() -> Message.cleanBody("x".repeat(Message.BODY_MAX + 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("1000");
    }

    @Test
    void markupIsKeptAsPlainText() {
        assertThat(Message.cleanBody("<b>hi</b>")).isEqualTo("<b>hi</b>");
    }

    @Test
    void newMessageIsUnreadAndMarkReadKeepsTheFirstTime() {
        User seller = user(2);
        User buyer = user(3);
        Message m = new Message(conversation(seller, buyer), buyer, "Hi", LocalDateTime.now());
        assertThat(m.isRead()).isFalse();
        assertThat(m.isFrom(3L)).isTrue();
        assertThat(m.isFrom(2L)).isFalse();

        LocalDateTime first = LocalDateTime.of(2026, 12, 1, 10, 0);
        m.markRead(first);
        m.markRead(first.plusHours(2));
        assertThat(m.getReadAt()).isEqualTo(first);
    }

    @Test
    void conversationKnowsBothMembersAndTheirCounterpart() {
        User seller = user(2);
        User buyer = user(3);
        Conversation c = conversation(seller, buyer);

        assertThat(c.isBuyer(3L)).isTrue();
        assertThat(c.isSeller(2L)).isTrue();
        assertThat(c.isParty(9L)).isFalse();
        assertThat(c.isParty(null)).isFalse();
        assertThat(c.counterpartOf(3L)).isSameAs(seller);
        assertThat(c.counterpartOf(2L)).isSameAs(buyer);
        assertThat(c.counterpartOf(9L)).isNull();
    }
}
