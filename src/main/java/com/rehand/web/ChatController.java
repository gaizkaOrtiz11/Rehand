package com.rehand.web;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.Message;
import com.rehand.dto.ChatStart;
import com.rehand.dto.ConversationRow;
import com.rehand.dto.InboxFilter;
import com.rehand.dto.MessageForm;
import com.rehand.dto.PageNav;
import com.rehand.exception.BusinessRuleException;
import com.rehand.service.AppUserDetails;
import com.rehand.service.ChatService;

/**
 * Chat pages: the inbox, a conversation thread with its reply form, the "Message seller" form of the
 * listing page and the "Message buyer / seller" page of an order. All routes need a login
 * (SecurityConfig: anyRequest().authenticated()); who may read and write is checked again in
 * {@link ChatService}. Every POST redirects (PRG); a rule or validation problem comes back as a flash
 * message and the typed text is kept in the form ({@code draftBody}).
 */
@Controller
public class ChatController {

    private static final String FLASH_ERROR = "flashError";
    private static final String DRAFT = "draftBody";

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    // ================================================================ inbox

    @GetMapping("/messages")
    public String inbox(@RequestParam(name = "show", required = false) String show,
                        @RequestParam(name = "page", required = false, defaultValue = "1") int page,
                        @AuthenticationPrincipal AppUserDetails me,
                        Model model) {
        InboxFilter filter = InboxFilter.parse(show);
        int pageIndex = Math.max(page, 1) - 1;
        Page<ConversationRow> rows = chatService.inbox(me.getId(), filter, pageIndex);
        if (rows.getTotalPages() > 0 && pageIndex >= rows.getTotalPages()) {
            pageIndex = rows.getTotalPages() - 1;
            rows = chatService.inbox(me.getId(), filter, pageIndex);
        }
        model.addAttribute("rows", rows);
        model.addAttribute("filter", filter);
        model.addAttribute("filters", InboxFilter.values());
        model.addAttribute("pageWindow", PageNav.window(rows.getNumber() + 1, rows.getTotalPages()));
        model.addAttribute("pageBase", "/messages?" + (filter == InboxFilter.ALL ? "" : "show=" + filter.getParam() + "&"));
        return "messages/inbox";
    }

    // ================================================================ thread

    @GetMapping("/messages/{id:\\d+}")
    public String thread(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("view", chatService.view(me.getId(), id));
        model.addAttribute("bodyMax", Message.BODY_MAX);
        return "messages/thread";
    }

    @PostMapping("/messages/{id:\\d+}")
    public String reply(@PathVariable Long id,
                        @Valid @ModelAttribute("messageForm") MessageForm form,
                        BindingResult binding,
                        @AuthenticationPrincipal AppUserDetails me,
                        RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return backWithError(redirect, firstError(binding), form, "redirect:/messages/" + id + "#composer");
        }
        try {
            chatService.reply(me.getId(), id, form.getBody());
            return "redirect:/messages/" + id + "#composer";
        } catch (BusinessRuleException e) {
            return backWithError(redirect, e.getMessage(), form, "redirect:/messages/" + id + "#composer");
        }
    }

    // ================================================================ from the listing page

    @PostMapping("/listings/{id:\\d+}/messages")
    public String fromListing(@PathVariable Long id,
                              @Valid @ModelAttribute("messageForm") MessageForm form,
                              BindingResult binding,
                              @AuthenticationPrincipal AppUserDetails me,
                              RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return backWithError(redirect, firstError(binding), form, "redirect:/listings/" + id + "#message-seller");
        }
        try {
            Message sent = chatService.sendFromListing(me.getId(), id, form.getBody());
            redirect.addFlashAttribute("flashSuccess", "Message sent. You will find the conversation under Messages.");
            return "redirect:/messages/" + sent.getConversation().getId() + "#composer";
        } catch (BusinessRuleException e) {
            return backWithError(redirect, e.getMessage(), form, "redirect:/listings/" + id + "#message-seller");
        }
    }

    // ================================================================ from an order

    @GetMapping("/orders/{id:\\d+}/messages")
    public String fromOrderPage(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        ChatStart start = chatService.startFromOrder(me.getId(), id);
        if (start.isExisting()) {
            return "redirect:/messages/" + start.getConversationId();
        }
        model.addAttribute("start", start);
        model.addAttribute("bodyMax", Message.BODY_MAX);
        return "messages/new";
    }

    @PostMapping("/orders/{id:\\d+}/messages")
    public String fromOrder(@PathVariable Long id,
                            @Valid @ModelAttribute("messageForm") MessageForm form,
                            BindingResult binding,
                            @AuthenticationPrincipal AppUserDetails me,
                            RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return backWithError(redirect, firstError(binding), form, "redirect:/orders/" + id + "/messages");
        }
        try {
            Message sent = chatService.sendFromOrder(me.getId(), id, form.getBody());
            return "redirect:/messages/" + sent.getConversation().getId() + "#composer";
        } catch (BusinessRuleException e) {
            return backWithError(redirect, e.getMessage(), form, "redirect:/orders/" + id + "/messages");
        }
    }

    // ================================================================ helpers

    private static String backWithError(RedirectAttributes redirect, String message, MessageForm form, String target) {
        redirect.addFlashAttribute(FLASH_ERROR, message);
        if (form.getBody() != null) {
            redirect.addFlashAttribute(DRAFT, form.getBody());
        }
        return target;
    }

    static String firstError(BindingResult binding) {
        FieldError error = binding.getFieldError("body");
        return error == null || error.getDefaultMessage() == null ? "Check your message and try again." : error.getDefaultMessage();
    }
}
