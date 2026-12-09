package com.rehand.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Conversation;
import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.Message;
import com.rehand.domain.NotificationType;
import com.rehand.domain.Order;
import com.rehand.domain.User;
import com.rehand.dto.ChatEntry;
import com.rehand.dto.ChatMessageJson;
import com.rehand.dto.ChatStart;
import com.rehand.dto.ChatTime;
import com.rehand.dto.ConversationRow;
import com.rehand.dto.ConversationView;
import com.rehand.dto.InboxFilter;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.ConversationRepository;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.MessageRepository;
import com.rehand.repository.OrderRepository;
import com.rehand.repository.UserRepository;

/**
 * Buyer-seller chat (module M5).
 *
 * <ul>
 *   <li>One conversation per listing and buyer. A member starts it from the listing page (not on their own
 *       listing, only while the item is for sale or reserved) or, buyer and seller alike, from an order.
 *       Later messages go to the same conversation.</li>
 *   <li>Only the buyer and the seller see a conversation; everyone else gets a 404. An administrator may
 *       read any conversation (moderation of reports) but cannot write in it.</li>
 *   <li>Bodies are plain text, 1 to 1000 characters after trimming ({@link Message#cleanBody(String)}).
 *       Banned members cannot send.</li>
 *   <li>Opening a conversation marks the other member's messages read and closes its new-message
 *       notifications. A new message notifies the recipient only when they have no unread notification
 *       for that conversation yet, so a burst of messages gives one notification.</li>
 * </ul>
 *
 * Starting a conversation locks the listing row first (the same lock order as offers and orders), so a
 * double submit cannot create the conversation twice.
 */
@Service
@Transactional
public class ChatService {

    public static final int PAGE_SIZE = 15;
    static final int NOTIFICATION_SNIPPET = 80;
    private static final DateTimeFormatter JSON_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ListingRepository listingRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public ChatService(ConversationRepository conversationRepository,
                       MessageRepository messageRepository,
                       ListingRepository listingRepository,
                       OrderRepository orderRepository,
                       UserRepository userRepository,
                       NotificationService notificationService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.listingRepository = listingRepository;
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    // ================================================================ header badge and listing page

    /**
     * Unread messages for the header link: in conversations where the user is buyer or seller, sent by the
     * other member, not read yet. One COUNT query; 0 for a guest.
     */
    @Transactional(readOnly = true)
    public long countUnreadMessages(Long userId) {
        return userId == null ? 0L : messageRepository.countUnreadForUser(userId);
    }

    /** The viewer's conversation about this listing, or null (the listing page then shows the first-message form). */
    @Transactional(readOnly = true)
    public Long conversationIdFor(Long listingId, Long buyerId) {
        if (listingId == null || buyerId == null) {
            return null;
        }
        return conversationRepository.findIdByListingAndBuyer(listingId, buyerId).orElse(null);
    }

    // ================================================================ sending

    /**
     * From the listing page: the viewer writes to the seller. Creates the conversation when it does not
     * exist yet, otherwise adds the message to it.
     */
    public Message sendFromListing(Long userId, Long listingId, String body) {
        User sender = requireSender(userId);
        Listing listing = listingRepository.findByIdForUpdate(listingId)
                .filter(l -> l.getStatus() != ListingStatus.REMOVED
                        && (l.getStatus() != ListingStatus.HIDDEN || l.isOwnedBy(userId)))
                .orElseThrow(() -> new NotFoundException("Listing not found: " + listingId));
        if (listing.isOwnedBy(userId)) {
            throw new BusinessRuleException("This is your own listing. Buyers write to you here, and you answer under Messages.");
        }
        Conversation conversation = conversationRepository.findByListingAndBuyer(listingId, userId).orElse(null);
        LocalDateTime now = LocalDateTime.now();
        if (conversation == null) {
            if (listing.getStatus() != ListingStatus.ACTIVE && listing.getStatus() != ListingStatus.RESERVED) {
                throw new BusinessRuleException("This item is no longer for sale, so you cannot start a conversation about it.");
            }
            conversation = conversationRepository.save(new Conversation(listing, sender, now));
        }
        return send(conversation, sender, body, now);
    }

    /** Reply inside an existing conversation (buyer or seller). */
    public Message reply(Long userId, Long conversationId, String body) {
        User sender = requireSender(userId);
        Conversation conversation = conversationRepository.findDetailById(conversationId)
                .orElseThrow(() -> new NotFoundException("Conversation not found: " + conversationId));
        if (!conversation.isParty(userId)) {
            if (sender.isAdmin()) {
                throw new BusinessRuleException("Administrators can read this conversation but cannot write in it.");
            }
            throw new NotFoundException("Conversation not found: " + conversationId);
        }
        return send(conversation, sender, body, LocalDateTime.now());
    }

    /**
     * From an order page, buyer or seller: writes in the conversation of the order's listing and buyer,
     * creating it when needed (the seller can then contact the buyer first, for example about shipping).
     */
    public Message sendFromOrder(Long userId, Long orderId, String body) {
        User sender = requireSender(userId);
        Order order = requireOrderParty(userId, orderId);
        Long listingId = order.getListing().getId();
        Long buyerId = order.getBuyer().getId();
        Listing listing = listingRepository.findByIdForUpdate(listingId)
                .orElseThrow(() -> new NotFoundException("Listing not found: " + listingId));
        LocalDateTime now = LocalDateTime.now();
        Conversation conversation = conversationRepository.findByListingAndBuyer(listingId, buyerId)
                .orElseGet(() -> conversationRepository.save(new Conversation(listing, order.getBuyer(), now)));
        return send(conversation, sender, body, now);
    }

    /** Checks the rules shared by every way of sending, saves the message and notifies the recipient. */
    private Message send(Conversation conversation, User sender, String body, LocalDateTime now) {
        String reason = closedReason(conversation, sender.getId());
        if (reason != null) {
            throw new BusinessRuleException(reason);
        }
        Message message = messageRepository.save(new Message(conversation, sender, body, now));
        User recipient = conversation.counterpartOf(sender.getId());
        String link = link(conversation);
        if (recipient != null && !messageRepository.existsUnreadNotification(recipient.getId(), NotificationType.NEW_MESSAGE, link)) {
            notificationService.notify(recipient, NotificationType.NEW_MESSAGE,
                    sender.getUsername() + " sent you a message about \"" + conversation.getListing().getTitle() + "\": "
                            + ChatTime.snippet(message.getBody(), NOTIFICATION_SNIPPET),
                    link);
        }
        return message;
    }

    /**
     * Why this member cannot write in the conversation now, or null when they can: a banned sender, a
     * banned other member, or a listing removed by moderation.
     */
    static String closedReason(Conversation conversation, Long userId) {
        User me = conversation.isBuyer(userId) ? conversation.getBuyer() : conversation.getSeller();
        User other = conversation.counterpartOf(userId);
        if (me != null && me.isBanned()) {
            return "Your account is blocked, so you cannot send messages.";
        }
        if (other != null && other.isBanned()) {
            return "This member's account is blocked, so the conversation is closed.";
        }
        if (conversation.getListing().getStatus() == ListingStatus.REMOVED) {
            return "This listing was removed, so the conversation is closed.";
        }
        return null;
    }

    // ================================================================ reading

    /** One page of the inbox, latest activity first, with the unread count of each conversation. */
    @Transactional(readOnly = true)
    public Page<ConversationRow> inbox(Long userId, InboxFilter filter, int pageIndex) {
        InboxFilter f = filter == null ? InboxFilter.ALL : filter;
        Pageable pageable = PageRequest.of(Math.max(pageIndex, 0), PAGE_SIZE,
                Sort.by(Sort.Order.desc("sentAt"), Sort.Order.desc("id")));
        Page<Message> page = messageRepository.findInbox(userId, f.getRole(), f.isUnreadOnly(), pageable);

        List<Long> ids = new ArrayList<>();
        for (Message m : page.getContent()) {
            ids.add(m.getConversation().getId());
            m.getConversation().getListing().getPhotos().size(); // cover photo for the thumbnail
        }
        Map<Long, Long> unread = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] row : messageRepository.countUnreadByConversation(userId, ids)) {
                unread.put((Long) row[0], ((Number) row[1]).longValue());
            }
        }
        LocalDate today = LocalDate.now();
        List<ConversationRow> rows = new ArrayList<>();
        for (Message m : page.getContent()) {
            rows.add(new ConversationRow(m, userId, unread.getOrDefault(m.getConversation().getId(), 0L), today));
        }
        return new PageImpl<>(rows, pageable, page.getTotalElements());
    }

    /**
     * The thread page. A member's visit marks the other member's messages read (and their new-message
     * notifications); an administrator's visit changes nothing.
     */
    public ConversationView view(Long viewerId, Long conversationId) {
        User viewer = requireUser(viewerId);
        Conversation conversation = conversationRepository.findDetailById(conversationId)
                .orElseThrow(() -> new NotFoundException("Conversation not found: " + conversationId));
        boolean party = conversation.isParty(viewerId);
        if (!party && !viewer.isAdmin()) {
            throw new NotFoundException("Conversation not found: " + conversationId);
        }
        Long firstUnread = null;
        if (party) {
            firstUnread = messageRepository.findFirstUnreadId(conversationId, viewerId).orElse(null);
            if (firstUnread != null) {
                messageRepository.markReadFor(conversationId, viewerId, LocalDateTime.now());
            }
            messageRepository.markNotificationsRead(viewerId, NotificationType.NEW_MESSAGE, link(conversation));
        }
        conversation.getListing().getPhotos().size();
        List<Message> thread = messageRepository.findThread(conversationId);
        Long rightSide = party ? viewerId : conversation.getSeller().getId();
        List<ChatEntry> entries = entries(thread, rightSide, firstUnread, LocalDate.now());
        String closed = party ? closedReason(conversation, viewerId) : null;
        return new ConversationView(conversation, entries, viewerId, !party, closed);
    }

    /** Builds the bubbles: date dividers on the first message of each day, and the "New" marker. */
    static List<ChatEntry> entries(List<Message> thread, Long rightSideUserId, Long firstUnreadId, LocalDate today) {
        List<ChatEntry> out = new ArrayList<>();
        LocalDate previous = null;
        for (Message m : thread) {
            LocalDate day = m.getSentAt() == null ? null : m.getSentAt().toLocalDate();
            String label = day != null && !day.equals(previous) ? ChatTime.dayLabel(day, today) : null;
            previous = day;
            boolean first = firstUnreadId != null && firstUnreadId.equals(m.getId());
            out.add(new ChatEntry(m, m.isFrom(rightSideUserId), label, first));
        }
        return out;
    }

    /**
     * Messages newer than {@code afterId} for the polling script, with the same rules as the page: members
     * only (or an administrator, read-only); a member's poll marks the new messages from the other member read.
     */
    public List<ChatMessageJson> since(Long viewerId, Long conversationId, long afterId) {
        User viewer = requireUser(viewerId);
        Conversation conversation = conversationRepository.findDetailById(conversationId)
                .orElseThrow(() -> new NotFoundException("Conversation not found: " + conversationId));
        boolean party = conversation.isParty(viewerId);
        if (!party && !viewer.isAdmin()) {
            throw new NotFoundException("Conversation not found: " + conversationId);
        }
        List<Message> newer = messageRepository.findAfter(conversationId, Math.max(afterId, 0L));
        Long rightSide = party ? viewerId : conversation.getSeller().getId();
        List<ChatMessageJson> out = new ArrayList<>();
        boolean unseen = false;
        for (Message m : newer) {
            out.add(new ChatMessageJson(m.getId(), m.isFrom(rightSide), m.getBody(),
                    m.getSentAt() == null ? "" : JSON_TIME.format(m.getSentAt())));
            unseen |= party && !m.isFrom(viewerId) && !m.isRead();
        }
        if (unseen) {
            messageRepository.markReadFor(conversationId, viewerId, LocalDateTime.now());
            messageRepository.markNotificationsRead(viewerId, NotificationType.NEW_MESSAGE, link(conversation));
        }
        return out;
    }

    /** "Message the buyer / seller" from an order: the existing conversation, or what the first-message page needs. */
    @Transactional(readOnly = true)
    public ChatStart startFromOrder(Long viewerId, Long orderId) {
        Order order = requireOrderParty(viewerId, orderId);
        Long id = conversationRepository.findIdByListingAndBuyer(order.getListing().getId(), order.getBuyer().getId())
                .orElse(null);
        order.getListing().getPhotos().size();
        return new ChatStart(order, viewerId, id);
    }

    // ================================================================ helpers

    private Order requireOrderParty(Long userId, Long orderId) {
        Order order = orderRepository.findDetailById(orderId)
                .orElseThrow(() -> new NotFoundException("Order not found: " + orderId));
        if (!order.isParty(userId)) {
            throw new NotFoundException("Order not found: " + orderId);
        }
        return order;
    }

    private User requireSender(Long userId) {
        User user = requireUser(userId);
        if (user.isBanned()) {
            throw new BusinessRuleException("Your account is blocked, so you cannot send messages.");
        }
        return user;
    }

    private User requireUser(Long userId) {
        if (userId == null) {
            throw new BusinessRuleException("Log in first.");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
    }

    /** The relative URL of a conversation, also the link of its notifications. */
    public static String link(Conversation conversation) {
        return "/messages/" + conversation.getId();
    }
}
