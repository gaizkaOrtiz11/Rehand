package com.rehand.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.User;
import com.rehand.dto.PasswordForm;
import com.rehand.dto.ProfileForm;
import com.rehand.exception.BusinessRuleException;
import com.rehand.service.AccountDeletionService;
import com.rehand.service.AppUserDetails;
import com.rehand.service.SessionInvalidator;
import com.rehand.service.UserService;

/**
 * The logged-in member's own profile: details, edit form, avatar, password and account deletion.
 * Every POST redirects afterwards (post/redirect/get) and reports the outcome as a flash message.
 * All routes need a login (SecurityConfig: anyRequest().authenticated()).
 */
@Controller
public class ProfileController {

    private static final String FLASH_SUCCESS = "flashSuccess";
    private static final String FLASH_ERROR = "flashError";

    private final UserService userService;
    private final AccountDeletionService accountDeletionService;
    private final SessionInvalidator sessionInvalidator;

    public ProfileController(UserService userService,
                             AccountDeletionService accountDeletionService,
                             SessionInvalidator sessionInvalidator) {
        this.userService = userService;
        this.accountDeletionService = accountDeletionService;
        this.sessionInvalidator = sessionInvalidator;
    }

    @GetMapping("/profile")
    public String view(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("profileUser", userService.getById(me.getId()));
        model.addAttribute("balance", userService.getWalletBalance(me.getId()));
        return "profile/view";
    }

    // ------------------------------------------------------------ edit details

    @GetMapping("/profile/edit")
    public String editForm(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User user = userService.getById(me.getId());
        model.addAttribute("profileUser", user);
        model.addAttribute("profileForm", new ProfileForm(user.getUsername(), user.getCity(), user.getBio()));
        return "profile/edit";
    }

    @PostMapping("/profile/edit")
    public String edit(@AuthenticationPrincipal AppUserDetails me,
                       @Valid @ModelAttribute("profileForm") ProfileForm form,
                       BindingResult result,
                       Model model,
                       RedirectAttributes redirect) {
        if (form.getUsername() != null && !result.hasFieldErrors("username")
                && userService.isUsernameTaken(form.getUsername(), me.getId())) {
            result.rejectValue("username", "username.taken", "That username is already taken. Please choose another.");
        }
        if (!result.hasErrors()) {
            try {
                User saved = userService.updateProfile(me.getId(), form);
                me.refreshFrom(saved);
                redirect.addFlashAttribute(FLASH_SUCCESS, "Your profile has been updated.");
                return "redirect:/profile";
            } catch (BusinessRuleException e) {
                result.reject("profile.failed", e.getMessage());
            }
        }
        model.addAttribute("profileUser", userService.getById(me.getId()));
        return "profile/edit";
    }

    // ------------------------------------------------------------------ avatar

    @PostMapping("/profile/avatar")
    public String uploadAvatar(@AuthenticationPrincipal AppUserDetails me,
                               @RequestParam(name = "avatar", required = false) MultipartFile avatar,
                               RedirectAttributes redirect) {
        try {
            User saved = userService.changeAvatar(me.getId(), avatar);
            me.refreshFrom(saved);
            redirect.addFlashAttribute(FLASH_SUCCESS, "Your photo has been updated.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(FLASH_ERROR, e.getMessage());
        }
        return "redirect:/profile/edit";
    }

    @PostMapping("/profile/avatar/remove")
    public String removeAvatar(@AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        User saved = userService.removeAvatar(me.getId());
        me.refreshFrom(saved);
        redirect.addFlashAttribute(FLASH_SUCCESS, "Your photo has been removed.");
        return "redirect:/profile/edit";
    }

    // ---------------------------------------------------------------- password

    @GetMapping("/profile/password")
    public String passwordForm(Model model) {
        model.addAttribute("passwordForm", new PasswordForm());
        return "profile/password";
    }

    @PostMapping("/profile/password")
    public String changePassword(@AuthenticationPrincipal AppUserDetails me,
                                 @Valid @ModelAttribute("passwordForm") PasswordForm form,
                                 BindingResult result,
                                 HttpServletRequest request,
                                 RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return "profile/password";
        }
        HttpSession session = request.getSession(false);
        try {
            // Every other session of the account is logged out; this one stays.
            userService.changePassword(me.getId(), form.getCurrentPassword(), form.getNewPassword(),
                    session == null ? null : session.getId());
        } catch (BusinessRuleException e) {
            result.reject("password.failed", e.getMessage());
            return "profile/password";
        }
        redirect.addFlashAttribute(FLASH_SUCCESS, "Your password has been changed. Other devices have been logged out.");
        return "redirect:/profile";
    }

    // ---------------------------------------------------------- delete account

    /**
     * Danger zone of the profile page: password and "I understand" checkbox. On success every session of the
     * account is expired, this browser is logged out (session invalidated, remember-me cookie cleared) and
     * sent to the home page with a flash message; on refusal the profile page shows why.
     */
    @PostMapping("/profile/delete")
    public String deleteAccount(@AuthenticationPrincipal AppUserDetails me,
                                @RequestParam(name = "password", required = false) String password,
                                @RequestParam(name = "understand", defaultValue = "false") boolean understand,
                                HttpServletRequest request,
                                HttpServletResponse response,
                                RedirectAttributes redirect) {
        AccountDeletionService.Outcome outcome;
        try {
            outcome = accountDeletionService.deleteAccount(me.getId(), password, understand);
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(FLASH_ERROR, e.getMessage());
            return "redirect:/profile#delete-account";
        }
        sessionInvalidator.expireAll(me.getId());
        new CookieClearingLogoutHandler("remember-me")
                .logout(request, response, SecurityContextHolder.getContext().getAuthentication());
        new SecurityContextLogoutHandler().logout(request, response, SecurityContextHolder.getContext().getAuthentication());
        redirect.addFlashAttribute(FLASH_SUCCESS, outcome == AccountDeletionService.Outcome.DELETED
                ? "Your account and everything in it have been deleted. Goodbye, and thank you for using Rehand."
                : "Your account has been closed and your personal details removed. Orders and reviews other members "
                        + "took part in are kept without your name. Goodbye, and thank you for using Rehand.");
        return "redirect:/";
    }
}
