package com.rehand.web;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.Review;
import com.rehand.domain.User;
import com.rehand.dto.PageNav;
import com.rehand.dto.ReviewForm;
import com.rehand.exception.BusinessRuleException;
import com.rehand.service.AppUserDetails;
import com.rehand.service.ReviewService;

/**
 * Leave a review on a completed order (form on {@code orders/detail.html}) and the paginated list of the
 * reviews a member received. The POST redirects back to the order (PRG); validation errors come back as a
 * flash message because the form lives on the order page.
 */
@Controller
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @PostMapping("/orders/{id:\\d+}/review")
    public String leaveReview(@PathVariable Long id,
                              @Valid @ModelAttribute("reviewForm") ReviewForm form,
                              BindingResult binding,
                              @AuthenticationPrincipal AppUserDetails me,
                              RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            redirect.addFlashAttribute("flashError", binding.getAllErrors().get(0).getDefaultMessage());
            redirect.addFlashAttribute("reviewComment", form.getComment());
            return "redirect:/orders/" + id + "#review";
        }
        try {
            Review review = reviewService.leaveReview(me.getId(), id, form);
            redirect.addFlashAttribute("flashSuccess",
                    "Thanks. Your review of " + review.getReviewee().getUsername() + " is published.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:/orders/" + id;
    }

    @GetMapping("/users/{id:\\d+}/reviews")
    public String reviews(@PathVariable Long id,
                          @RequestParam(name = "page", defaultValue = "1") int page,
                          Model model) {
        User member = reviewService.requireVisibleMember(id);
        Page<Review> reviews = reviewService.received(id, Math.max(page, 1) - 1);
        if (reviews.getTotalPages() > 0 && reviews.getNumber() >= reviews.getTotalPages()) {
            reviews = reviewService.received(id, reviews.getTotalPages() - 1);
        }
        model.addAttribute("member", member);
        model.addAttribute("rating", reviewService.summary(id));
        model.addAttribute("reviews", reviews);
        model.addAttribute("pageWindow", PageNav.window(reviews.getNumber() + 1, reviews.getTotalPages()));
        model.addAttribute("pageBase", "/users/" + id + "/reviews?");
        return "reviews/list";
    }
}
