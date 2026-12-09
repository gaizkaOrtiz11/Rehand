package com.rehand.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import com.rehand.exception.BusinessRuleException;

/**
 * One chat message (table {@code messages}). {@code readAt} null means the recipient has not opened the
 * conversation since the message arrived. The body is plain text: templates render it with th:text and
 * the script with textContent, so markup in it is shown as typed and never interpreted.
 *
 * The column is VARCHAR(2000); the application allows {@value #BODY_MAX} characters, so there is room
 * for multi-byte text and line breaks.
 */
@Entity
@Table(name = "messages")
public class Message {

    public static final int BODY_MAX = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @Column(name = "body", nullable = false, length = 2000)
    private String body;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private LocalDateTime sentAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    protected Message() {
        // required by JPA
    }

    /** A new unread message. The body is checked and cleaned with {@link #cleanBody(String)}. */
    public Message(Conversation conversation, User sender, String body, LocalDateTime now) {
        this.conversation = Objects.requireNonNull(conversation, "conversation");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.body = cleanBody(body);
        this.sentAt = now == null ? LocalDateTime.now() : now;
    }

    @PrePersist
    void onCreate() {
        if (sentAt == null) {
            sentAt = LocalDateTime.now();
        }
    }

    /**
     * The body as it is stored: Windows and old Mac line breaks become "\n", surrounding white space is
     * removed, and more than two empty lines in a row are reduced to one. Throws when the result is empty
     * or longer than {@value #BODY_MAX} characters.
     */
    public static String cleanBody(String text) {
        if (text == null) {
            throw new BusinessRuleException("Write a message first.");
        }
        String clean = text.replace("\r\n", "\n").replace('\r', '\n').strip()
                .replaceAll("\n{3,}", "\n\n");
        if (clean.isEmpty()) {
            throw new BusinessRuleException("Write a message first.");
        }
        if (clean.length() > BODY_MAX) {
            throw new BusinessRuleException("A message can be up to " + BODY_MAX + " characters long (yours has "
                    + clean.length() + ").");
        }
        return clean;
    }

    public boolean isRead() {
        return readAt != null;
    }

    /** Marks the message read at {@code now}; a message that is already read keeps its first time. */
    public void markRead(LocalDateTime now) {
        if (readAt == null) {
            readAt = now == null ? LocalDateTime.now() : now;
        }
    }

    public boolean isFrom(Long userId) {
        return userId != null && sender != null && userId.equals(sender.getId());
    }

    // ------------------------------------------------------------ getters

    public Long getId() {
        return id;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public User getSender() {
        return sender;
    }

    public String getBody() {
        return body;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Message other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
