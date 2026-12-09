package com.rehand.web;

import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.dto.NotificationRow;
import com.rehand.dto.PageNav;
import com.rehand.service.AppUserDetails;
import com.rehand.service.NotificationQueryService;
import com.rehand.service.NotificationService;

/** The notifications page {@code /notifications}: list with an Unread/All filter, open (marks read), mark all read. */
@Controller
public class NotificationController {

    private final NotificationQueryService queryService;
    private final NotificationService notificationService;

    public NotificationController(NotificationQueryService queryService, NotificationService notificationService) {
        this.queryService = queryService;
        this.notificationService = notificationService;
    }

    @GetMapping("/notifications")
    public String list(@RequestParam(name = "filter", required = false) String filter,
                       @RequestParam(name = "page", defaultValue = "1") int page,
                       @AuthenticationPrincipal AppUserDetails me,
                       Model model) {
        boolean unreadOnly = isUnread(filter);
        Page<NotificationRow> rows = queryService.page(me.getId(), unreadOnly, page - 1);
        model.addAttribute("rows", rows);
        model.addAttribute("filter", unreadOnly ? "unread" : "all");
        model.addAttribute("unreadCount", notificationService.countUnread(me.getId()));
        model.addAttribute("pageWindow", PageNav.window(rows.getNumber() + 1, rows.getTotalPages()));
        model.addAttribute("pageBase", unreadOnly ? "/notifications?filter=unread&" : "/notifications?");
        return "notifications/list";
    }

    /** Marks the notification as read and opens its link (or comes back to the list when it has none). */
    @PostMapping("/notifications/{id:\\d+}/read")
    public String read(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me) {
        String link = queryService.markRead(me.getId(), id);
        return "redirect:" + (link != null ? link : "/notifications");
    }

    @PostMapping("/notifications/read-all")
    public String readAll(@RequestParam(name = "filter", required = false) String filter,
                          @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        int changed = queryService.markAllRead(me.getId());
        redirect.addFlashAttribute("flashSuccess", changed == 0 ? "Everything was already read."
                : (changed == 1 ? "1 notification marked as read." : changed + " notifications marked as read."));
        return isUnread(filter) ? "redirect:/notifications?filter=unread" : "redirect:/notifications";
    }

    static boolean isUnread(String filter) {
        return "unread".equalsIgnoreCase(filter == null ? "" : filter.trim());
    }
}
