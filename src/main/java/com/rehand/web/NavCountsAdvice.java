package com.rehand.web;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.rehand.dto.NavCounts;
import com.rehand.service.AppUserDetails;
import com.rehand.service.ChatService;
import com.rehand.service.NotificationService;

/**
 * Adds {@code navCounts} (unread notifications and messages) to the model of every page, for the
 * badges in the header (fragments/layout.html). Guests get null. Two COUNT queries on indexed columns;
 * skipped for JSON endpoints under /api and for fetch() requests, which render no header.
 * Static resources never reach a controller, so the advice does not run for them.
 */
@ControllerAdvice
public class NavCountsAdvice {

    /** Header value sent by static/js/*.js fetch() calls. */
    public static final String FETCH_HEADER = "X-Requested-With";

    private final NotificationService notificationService;
    private final ChatService chatService;

    public NavCountsAdvice(NotificationService notificationService, ChatService chatService) {
        this.notificationService = notificationService;
        this.chatService = chatService;
    }

    @ModelAttribute("navCounts")
    public NavCounts navCounts(HttpServletRequest request, @AuthenticationPrincipal AppUserDetails me) {
        if (me == null || skip(pathOf(request), request.getHeader(FETCH_HEADER))) {
            return null;
        }
        Long userId = me.getId();
        return new NavCounts(notificationService.countUnread(userId), chatService.countUnreadMessages(userId));
    }

    /** True for paths and requests that never render the page header. */
    static boolean skip(String path, String requestedWith) {
        if (requestedWith != null && !requestedWith.isBlank()) {
            return true;
        }
        return path != null && (path.equals("/api") || path.startsWith("/api/"));
    }

    private static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        if (uri != null && context != null && !context.isEmpty() && uri.startsWith(context)) {
            return uri.substring(context.length());
        }
        return uri;
    }
}
