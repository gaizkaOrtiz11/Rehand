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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.Report;
import com.rehand.dto.PageNav;
import com.rehand.dto.ReportForm;
import com.rehand.exception.BusinessRuleException;
import com.rehand.service.AppUserDetails;
import com.rehand.service.ReportService;

/**
 * Members report a listing or a member (small forms on the listing page and the seller page) and see
 * the reports they sent. Every POST redirects back to the reported page with a flash message.
 */
@Controller
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @PostMapping("/reports")
    public String report(@Valid @ModelAttribute("reportForm") ReportForm form,
                         BindingResult binding,
                         @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        String back = backTo(form);
        if (binding.hasErrors()) {
            redirect.addFlashAttribute("flashError", firstError(binding));
            return "redirect:" + back;
        }
        try {
            reportService.report(me.getId(), form);
            redirect.addFlashAttribute("flashSuccess",
                    "Thanks for the report. An administrator will look at it. You can follow it under My reports.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:" + back;
    }

    @GetMapping("/reports/mine")
    public String mine(@RequestParam(name = "page", defaultValue = "1") int page,
                       @AuthenticationPrincipal AppUserDetails me,
                       Model model) {
        Page<Report> reports = reportService.sentBy(me.getId(), Math.max(page, 1) - 1);
        model.addAttribute("reports", reports);
        model.addAttribute("pageWindow", PageNav.window(reports.getNumber() + 1, reports.getTotalPages()));
        model.addAttribute("pageBase", "/reports/mine?");
        return "reports/mine";
    }

    /** The first validation message; a value that could not be converted (a forged reason) gets a plain message. */
    static String firstError(BindingResult binding) {
        for (FieldError e : binding.getFieldErrors()) {
            if (e.isBindingFailure()) {
                return "Choose a reason from the list.";
            }
        }
        return binding.getAllErrors().get(0).getDefaultMessage();
    }

    /** The page the form came from: the listing, the member page, or the home page. Ids only, never a URL. */
    static String backTo(ReportForm form) {
        if (form.getListingId() != null && form.getUserId() == null) {
            return "/listings/" + form.getListingId();
        }
        if (form.getUserId() != null && form.getListingId() == null) {
            return "/users/" + form.getUserId();
        }
        return "/";
    }
}
