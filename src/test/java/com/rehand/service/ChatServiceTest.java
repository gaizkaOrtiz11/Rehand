package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Conversation;
import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.Message;
import com.rehand.domain.NotificationType;
import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.dto.ChatEntry;
import com.rehand.dto.ChatMessageJson;
import com.rehand.dto.ConversationView;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.ConversationRepository;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.MessageRepository;
import com.rehand.repository.OrderRepository;
import com.rehand.repository.UserRepository;

/** Plain JUnit and Mockito: the chat rules of {@link ChatService} without Spring or a database. */
class ChatServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long SELLER_ID = 2L;
    private static final long BUYER_ID = 3L;
    private static final long STRANGER_ID = 9L;
    private static final long LISTING_ID = 1000L;
    private static final long CONVERSATION_ID = 8000L;

    private ConversationRepository conversations;
    private MessageRepository messages;
    private ListingRepository listings;
    private UserRepository users;
    private NotificationService notifications;
    private ChatService service;

    private User admin;
    private User seller;
    private User buyer;
    private Listing listing;
    private long nextId = 8100L;

    @BeforeEach
    void setUp() {
        conversations = mock(ConversationRepository.class);
        messages = mock(MessageRepository.class);
        listings = mock(ListingRepository.class);
        users = mock(UserRepository.class);
        notifications = mock(NotificationService.class);
        service = new ChatService(conversations, messages, listings, mock(OrderRepository.class), users, notifications);

        admin = user(ADMIN_ID);
        admin.setRole(Role.ADMIN);
        seller = user(SELLER_ID);
        buyer = user(BUYER_ID);
        user(STRANGER_ID);

        listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", LISTING_ID);
        listing.setSeller(seller);
        listing.setTitle("Quilted puffer jacket");
        listing.setPrice(new BigDecimal("38.00"));
        when(listings.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(listing));
        when(conversations.findByListingAndBuyer(eq(LISTING_ID), any())).thenReturn(Optional.empty());
        when(conversations.save(any(Conversation.class))).thenAnswer(inv -> {
            Conversation c = inv.getArgument(0);
            ReflectionTestUtils.setField(c, "id", CONVERSATION_ID);
            return c;
        });
        when(messages.save(any(Message.class))).thenAnswer(inv -> {
            Message m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", nextId++);
            return m;
        });
        when(messages.findFirstUnreadId(any(), any())).thenReturn(Optional.empty());
        when(messages.findThread(any())).thenReturn(List.of());
    }

    private User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("user" + id);
        u.setRole(Role.MEMBER);
        u.setStatus(UserStatus.ACTIVE);
        when(users.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    /** A stored conversation between the buyer and the seller about the listing. */
    private Conversation existing() {
        Conversation c = new Conversation(listing, buyer, LocalDateTime.now().minusDays(1));
        ReflectionTestUtils.setField(c, "id", CONVERSATION_ID);
        when(conversations.findDetailById(CONVERSATION_ID)).thenReturn(Optional.of(c));
        when(conversations.findByListingAndBuyer(LISTING_ID, BUYER_ID)).thenReturn(Optional.of(c));
        return c;
    }

    private Message message(Conversation c, User from, LocalDateTime at) {
        Message m = new Message(c, from, "text " + nextId, at);
        ReflectionTestUtils.setField(m, "id", nextId++);
        return m;
    }

    // ================================================================ header badge

    @Test
    void unreadCountIsZeroForGuestsAndOneQueryForMembers() {
        when(messages.countUnreadForUser(SELLER_ID)).thenReturn(4L);
        assertThat(service.countUnreadMessages(null)).isZero();
        assertThat(service.countUnreadMessages(SELLER_ID)).isEqualTo(4L);
    }

    // ================================================================ start from the listing page

    @Test
    void firstMessageCreatesTheConversationAndNotifiesTheSeller() {
        Message sent = service.sendFromListing(BUYER_ID, LISTING_ID, "  Is it still available?  ");

        assertThat(sent.getBody()).isEqualTo("Is it still available?");
        assertThat(sent.getConversation().getBuyer()).isSameAs(buyer);
        assertThat(sent.getConversation().getId()).isEqualTo(CONVERSATION_ID);
        verify(conversations).save(any(Conversation.class));
        verify(notifications).notify(eq(seller), eq(NotificationType.NEW_MESSAGE), anyString(), eq("/messages/8000"));
    }

    @Test
    void secondMessageFromTheListingPageReusesTheConversation() {
        existing();
        service.sendFromListing(BUYER_ID, LISTING_ID, "One more question");
        verify(conversations, never()).save(any(Conversation.class));
    }

    @Test
    void noSecondNotificationWhileTheFirstIsUnread() {
        existing();
        when(messages.existsUnreadNotification(SELLER_ID, NotificationType.NEW_MESSAGE, "/messages/8000")).thenReturn(true);
        service.sendFromListing(BUYER_ID, LISTING_ID, "Hello again");
        verify(notifications, never()).notify(any(), any(), anyString(), anyString());
    }

    @Test
    void sellerCannotWriteToTheirOwnListing() {
        assertThatThrownBy(() -> service.sendFromListing(SELLER_ID, LISTING_ID, "Hi"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void bannedMemberCannotSend() {
        buyer.setStatus(UserStatus.BANNED);
        assertThatThrownBy(() -> service.sendFromListing(BUYER_ID, LISTING_ID, "Hi"))
                .isInstanceOf(BusinessRuleException.class);
        verify(messages, never()).save(any(Message.class));
    }

    @Test
    void noNewConversationAboutASoldItem() {
        listing.setStatus(ListingStatus.SOLD);
        assertThatThrownBy(() -> service.sendFromListing(BUYER_ID, LISTING_ID, "Hi"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void removedListingIsNotFound() {
        listing.setStatus(ListingStatus.REMOVED);
        assertThatThrownBy(() -> service.sendFromListing(BUYER_ID, LISTING_ID, "Hi"))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void emptyBodyIsRefused() {
        assertThatThrownBy(() -> service.sendFromListing(BUYER_ID, LISTING_ID, "   "))
                .isInstanceOf(BusinessRuleException.class);
    }

    // ================================================================ replies

    @Test
    void sellerRepliesAndTheBuyerIsNotified() {
        existing();
        service.reply(SELLER_ID, CONVERSATION_ID, "Yes, it is");
        verify(notifications).notify(eq(buyer), eq(NotificationType.NEW_MESSAGE), anyString(), eq("/messages/8000"));
    }

    @Test
    void strangerCannotReplyAndAdminIsReadOnly() {
        existing();
        assertThatThrownBy(() -> service.reply(STRANGER_ID, CONVERSATION_ID, "Hi"))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.reply(ADMIN_ID, CONVERSATION_ID, "Hi"))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void conversationWithABannedMemberIsClosed() {
        Conversation c = existing();
        seller.setStatus(UserStatus.BANNED);
        assertThat(ChatService.closedReason(c, BUYER_ID)).contains("blocked");
        assertThatThrownBy(() -> service.reply(BUYER_ID, CONVERSATION_ID, "Hi"))
                .isInstanceOf(BusinessRuleException.class);
    }

    // ================================================================ reading

    @Test
    void openingTheThreadMarksTheOtherMembersMessagesRead() {
        existing();
        when(messages.findFirstUnreadId(CONVERSATION_ID, SELLER_ID)).thenReturn(Optional.of(8004L));

        ConversationView view = service.view(SELLER_ID, CONVERSATION_ID);

        assertThat(view.isAdminView()).isFalse();
        assertThat(view.isCanReply()).isTrue();
        verify(messages).markReadFor(eq(CONVERSATION_ID), eq(SELLER_ID), any(LocalDateTime.class));
        verify(messages).markNotificationsRead(SELLER_ID, NotificationType.NEW_MESSAGE, "/messages/8000");
    }

    @Test
    void strangersGetNotFoundAndAdminsReadWithoutMarking() {
        existing();
        assertThatThrownBy(() -> service.view(STRANGER_ID, CONVERSATION_ID)).isInstanceOf(NotFoundException.class);

        ConversationView view = service.view(ADMIN_ID, CONVERSATION_ID);
        assertThat(view.isAdminView()).isTrue();
        assertThat(view.isCanReply()).isFalse();
        verify(messages, never()).markReadFor(any(), any(), any());
    }

    @Test
    void pollingReturnsNewerMessagesWithMineFlag() {
        Conversation c = existing();
        LocalDateTime now = LocalDateTime.now();
        Message fromBuyer = message(c, buyer, now.minusMinutes(2));
        Message fromSeller = message(c, seller, now.minusMinutes(1));
        when(messages.findAfter(CONVERSATION_ID, 5L)).thenReturn(List.of(fromBuyer, fromSeller));

        List<ChatMessageJson> json = service.since(BUYER_ID, CONVERSATION_ID, 5L);

        assertThat(json).hasSize(2);
        assertThat(json.get(0).mine()).isTrue();
        assertThat(json.get(1).mine()).isFalse();
        assertThat(json.get(1).sentAt()).hasSize(19);
        verify(messages).markReadFor(eq(CONVERSATION_ID), eq(BUYER_ID), any(LocalDateTime.class));
    }

    @Test
    void pollingByAStrangerIsNotFound() {
        existing();
        assertThatThrownBy(() -> service.since(STRANGER_ID, CONVERSATION_ID, 0L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void entriesGetOneDividerPerDayAndTheNewMarker() {
        Conversation c = existing();
        LocalDate today = LocalDate.of(2026, 12, 6);
        Message a = message(c, buyer, LocalDateTime.of(2026, 12, 5, 10, 0));
        Message b = message(c, seller, LocalDateTime.of(2026, 12, 5, 11, 0));
        Message d = message(c, buyer, LocalDateTime.of(2026, 12, 6, 9, 0));

        List<ChatEntry> entries = ChatService.entries(List.of(a, b, d), SELLER_ID, d.getId(), today);

        assertThat(entries).extracting(ChatEntry::getDayLabel).containsExactly("Yesterday", null, "Today");
        assertThat(entries).extracting(ChatEntry::isMine).containsExactly(false, true, false);
        assertThat(entries).extracting(ChatEntry::isFirstUnread).containsExactly(false, false, true);
    }
}
