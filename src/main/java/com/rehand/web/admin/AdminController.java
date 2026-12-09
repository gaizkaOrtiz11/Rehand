package com.rehand.web.admin;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.OrderStatus;
import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.dto.PageNav;
import com.rehand.exception.BusinessRuleException;
import com.rehand.service.AdminService;
import com.rehand.service.AppUserDetails;

/**
 * Admin dashboard, user management and listing moderation. All of /admin/** needs ROLE_ADMIN
 * (SecurityConfig) and AdminService checks the role again. Every POST redirects (PRG) with a flash message.
 */
@Controller
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    // ================================================================ dashboard

    @GetMapping("/admin")
    public String dashboard(@RequestParam(name = "period", required = false) String period,
                            @AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("view", adminService.dashboard(me.getId(), period));
        model.addAttribute("periods", AdminService.PERIODS);
        model.addAttribute("orderStatuses", List.of(OrderStatus.values()));
        return "admin/dashboard";
    }

    // ================================================================ users

    @GetMapping("/admin/users")
    public String users(@RequestParam(name = "q", required = false) String q,
                        @RequestParam(name = "status", required = false) String status,
                        @RequestParam(name = "role", required = false) String role,
                        @RequestParam(name = "page", defaultValue = "1") int page,
                        @AuthenticationPrincipal AppUserDetails me, Model model) {
        UserStatus statusFilter = AdminSupport.parse(UserStatus.class, status);
        Role roleFilter = AdminSupport.parse(Role.class, role);
        String query = q == null ? "" : q.trim();
        Page<User> users = adminService.users(me.getId(), query, statusFilter, roleFilter, Math.max(page, 1) - 1);
        if (users.getTotalPages() > 0 && users.getNumber() >= users.getTotalPages()) {
            users = adminService.users(me.getId(), query, statusFilter, roleFilter, users.getTotalPages() - 1);
        }
        String base = "/admin/users?" + AdminSupport.param("q", query)
                + AdminSupport.param("status", statusFilter == null ? null : statusFilter.name())
                + AdminSupport.param("role", roleFilter == null ? null : roleFilter.name());
        model.addAttribute("users", users);
        model.addAttribute("q", query);
        model.addAttribute("statusFilter", statusFilter);
        model.addAttribute("roleFilter", roleFilter);
        model.addAttribute("statuses", List.of(UserStatus.values()));
        model.addAttribute("roles", List.of(Role.values()));
        model.addAttribute("meId", me.getId());
        model.addAttribute("pageWindow", PageNav.window(users.getNumber() + 1, users.getTotalPages()));
        model.addAttribute("pageBase", base);
        model.addAttribute("back", base + "page=" + (users.getNumber() + 1));
        return "admin/users";
    }

    @PostMapping("/admin/users/{id:\\d+}/ban")
    public String ban(@PathVariable Long id, @RequestParam(name = "back", required = false) String back,
                      @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            int hidden = adminService.banUser(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, "The member was banned"
                    + (hidden == 0 ? "." : " and " + hidden + (hidden == 1 ? " listing was" : " listings were") + " hidden."));
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return AdminSupport.back(back, "/admin/users");
    }

    @PostMapping("/admin/users/{id:\\d+}/unban")
    public String unban(@PathVariable Long id, @RequestParam(name = "back", required = false) String back,
                        @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            User user = adminService.unbanUser(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, user.getUsername()
                    + " can log in again. Their hidden listings stay hidden until they make them available.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return AdminSupport.back(back, "/admin/users");
    }

    @PostMapping("/admin/users/{id:\\d+}/role")
    public String role(@PathVariable Long id, @RequestParam(name = "role", required = false) String role,
                       @RequestParam(name = "back", required = false) String back,
                       @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            User user = adminService.changeRole(me.getId(), id, AdminSupport.parse(Role.class, role));
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, user.getUsername() + " is now "
                    + (user.isAdmin() ? "an administrator." : "a member."));
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return AdminSupport.back(back, "/admin/users");
    }

    // ================================================================ listings

    @GetMapping("/admin/listings")
    public String listings(@RequestParam(name = "q", required = false) String q,
                           @RequestParam(name = "status", required = false) String status,
                           @RequestParam(name = "page", defaultValue = "1") int page,
                           @AuthenticationPrincipal AppUserDetails me, Model model) {
        ListingStatus statusFilter = AdminSupport.parse(ListingStatus.class, status);
        String query = q == null ? "" : q.trim();
        Page<Listing> listings = adminService.listings(me.getId(), query, statusFilter, Math.max(page, 1) - 1);
        if (listings.getTotalPages() > 0 && listings.getNumber() >= listings.getTotalPages()) {
            listings = adminService.listings(me.getId(), query, statusFilter, listings.getTotalPages() - 1);
        }
        String base = "/admin/listings?" + AdminSupport.param("q", query)
                + AdminSupport.param("status", statusFilter == null ? null : statusFilter.name());
        model.addAttribute("listings", listings);
        model.addAttribute("q", query);
        model.addAttribute("statusFilter", statusFilter);
        model.addAttribute("statuses", List.of(ListingStatus.values()));
        model.addAttribute("pageWindow", PageNav.window(listings.getNumber() + 1, listings.getTotalPages()));
        model.addAttribute("pageBase", base);
        model.addAttribute("back", base + "page=" + (listings.getNumber() + 1));
        return "admin/listings";
    }

    @PostMapping("/admin/listings/{id:\\d+}/remove")
    public String remove(@PathVariable Long id, @RequestParam(name = "back", required = false) String back,
                         @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            Listing listing = adminService.removeListing(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS,
                    "\"" + listing.getTitle() + "\" was removed and the seller was told.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return AdminSupport.back(back, "/admin/listings");
    }

    @PostMapping("/admin/listings/{id:\\d+}/restore")
    public String restore(@PathVariable Long id, @RequestParam(name = "back", required = false) String back,
                          @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            Listing listing = adminService.restoreListing(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, "\"" + listing.getTitle() + "\" is for sale again.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return AdminSupport.back(back, "/admin/listings");
    }
}
