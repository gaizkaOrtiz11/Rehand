package com.rehand.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.rehand.domain.Message;
import com.rehand.domain.NotificationType;

/**
 * Chat messages. "Unread for a user" always means: in a conversation where the user is the buyer or the
 * seller, sent by the other member, {@code read_at} still null. The index {@code idx_messages_unread}
 * (conversation_id, sender_id, read_at) serves these queries.
 *
 * Two queries touch the notifications table on purpose (chat only reads and closes its own NEW_MESSAGE
 * rows): one new-message notification per conversation is enough until the member reads it.
 */
public interface MessageRepository extends JpaRepository<Message, Long> {

    /** Sender of a message is "the other party" for this user, the user is buyer or seller of the conversation. */
    String UNREAD_FOR_USER = " m.readAt is null and m.sender.id <> :userId "
            + "and (m.conversation.buyer.id = :userId or m.conversation.listing.seller.id = :userId) ";

    /** The latest message of each conversation (the highest id, ids grow with time). */
    String LATEST = " m.id = (select max(m2.id) from Message m2 where m2.conversation = c) ";

    /** Role filter: 0 all, 1 buying (user is the buyer), 2 selling (user owns the listing). */
    String FILTERS = " and (c.buyer.id = :userId or l.seller.id = :userId) "
            + "and (:role = 0 or (:role = 1 and c.buyer.id = :userId) or (:role = 2 and l.seller.id = :userId)) "
            + "and (:unreadOnly = false or exists (select u.id from Message u where u.conversation = c "
            + "and u.sender.id <> :userId and u.readAt is null)) ";

    /** The header badge: one COUNT over the user's conversations. */
    @Query("select count(m) from Message m where" + UNREAD_FOR_USER)
    long countUnreadForUser(@Param("userId") Long userId);

    /**
     * Inbox: the latest message of every conversation of the user, with conversation, listing, seller, buyer
     * and sender. The Pageable carries the sort (latest activity first).
     */
    @Query(value = "select m from Message m join fetch m.sender join fetch m.conversation c join fetch c.listing l "
            + "join fetch l.seller join fetch c.buyer where" + LATEST + FILTERS,
            countQuery = "select count(m) from Message m join m.conversation c join c.listing l where" + LATEST + FILTERS)
    Page<Message> findInbox(@Param("userId") Long userId,
                            @Param("role") int role,
                            @Param("unreadOnly") boolean unreadOnly,
                            Pageable pageable);

    /** Unread messages per conversation for the inbox badges: rows of {conversationId, count}. */
    @Query("select m.conversation.id, count(m) from Message m where m.conversation.id in :ids "
            + "and m.sender.id <> :userId and m.readAt is null group by m.conversation.id")
    List<Object[]> countUnreadByConversation(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);

    /** The whole thread, oldest first, with the senders. */
    @Query("select m from Message m join fetch m.sender where m.conversation.id = :conversationId "
            + "order by m.sentAt asc, m.id asc")
    List<Message> findThread(@Param("conversationId") Long conversationId);

    /** Messages newer than {@code afterId} (the polling script), oldest first, with the senders. */
    @Query("select m from Message m join fetch m.sender where m.conversation.id = :conversationId "
            + "and m.id > :afterId order by m.id asc")
    List<Message> findAfter(@Param("conversationId") Long conversationId, @Param("afterId") Long afterId);

    /** The oldest message this user has not read yet in the conversation (for the "New" divider). */
    @Query("select min(m.id) from Message m where m.conversation.id = :conversationId "
            + "and m.sender.id <> :userId and m.readAt is null")
    Optional<Long> findFirstUnreadId(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

    /** Marks the other member's messages read. Run before the thread is loaded, so the loaded rows are current. */
    @Modifying
    @Query("update Message m set m.readAt = :now where m.conversation.id = :conversationId "
            + "and m.sender.id <> :userId and m.readAt is null")
    int markReadFor(@Param("conversationId") Long conversationId, @Param("userId") Long userId,
                    @Param("now") LocalDateTime now);

    /** True when the user still has an unread notification of this type pointing at this link. */
    @Query("select case when count(n) > 0 then true else false end from Notification n "
            + "where n.user.id = :userId and n.type = :type and n.linkUrl = :link and n.read = false")
    boolean existsUnreadNotification(@Param("userId") Long userId, @Param("type") NotificationType type,
                                     @Param("link") String link);

    /** Opening a conversation also closes its new-message notifications, so the next message notifies again. */
    @Modifying
    @Query("update Notification n set n.read = true "
            + "where n.user.id = :userId and n.type = :type and n.linkUrl = :link and n.read = false")
    int markNotificationsRead(@Param("userId") Long userId, @Param("type") NotificationType type,
                              @Param("link") String link);
}
