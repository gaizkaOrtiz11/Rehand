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

import com.rehand.dto.FollowState;
import com.rehand.dto.FollowedSeller;
import com.rehand.dto.PageNav;
import com.rehand.service.AppUserDetails;
import com.rehand.service.FollowService;

/** Follow / unfollow a seller and the "Following" page. */
@Controller
public class FollowController {

    private final FollowService followService;

    public FollowController(FollowService followService) {
        this.followService = followService;
    }

    @PostMapping("/users/{id:\\d+}/follow")
    public String toggle(@PathVariable Long id,
                         @RequestParam(name = "from", required = false) String from,
                         @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        FollowState state = followService.toggle(me.getId(), id);
        redirect.addFlashAttribute("flashSuccess", state.isFollowing()
                ? "You follow this seller now. New listings from them show up in your notifications."
                : "You no longer follow this seller.");
        return "following".equals(from) ? "redirect:/following" : "redirect:/users/" + id;
    }

    @GetMapping("/following")
    public String list(@RequestParam(name = "page", defaultValue = "1") int page,
                       @AuthenticationPrincipal AppUserDetails me, Model model) {
        Page<FollowedSeller> sellers = followService.following(me.getId(), page - 1);
        model.addAttribute("sellers", sellers);
        model.addAttribute("pageWindow", PageNav.window(sellers.getNumber() + 1, sellers.getTotalPages()));
        model.addAttribute("pageBase", "/following?");
        model.addAttribute("tab", "following");
        return "favorites/following";
    }
}
