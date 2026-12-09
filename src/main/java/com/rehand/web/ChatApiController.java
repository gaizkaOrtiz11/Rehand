package com.rehand.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rehand.dto.ChatMessageJson;
import com.rehand.service.AppUserDetails;
import com.rehand.service.ChatService;

/**
 * JSON for the thread page's polling script (progressive enhancement, see static/js/messages.js).
 * {@code GET /api/messages/{conversationId}/since?after={lastMessageId}} returns the newer messages as
 * {@code [{"id":12,"mine":false,"body":"...","sentAt":"2026-12-06T14:05:00"}]}. Same authorization as the
 * page (members, or an administrator read-only; anyone else gets a 404), and a member's request marks the
 * new messages from the other member read. A GET only reads and marks read, so it needs no CSRF token.
 */
@RestController
@RequestMapping("/api/messages")
public class ChatApiController {

    private final ChatService chatService;

    public ChatApiController(ChatService chatService) {
        this.chatService = chatService;
    }

    @GetMapping("/{id:\\d+}/since")
    public List<ChatMessageJson> since(@PathVariable Long id,
                                       @RequestParam(name = "after", defaultValue = "0") long after,
                                       @AuthenticationPrincipal AppUserDetails me) {
        return chatService.since(me.getId(), id, after);
    }
}
