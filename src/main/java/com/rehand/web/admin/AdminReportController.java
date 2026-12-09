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

import com.rehand.domain.Report;
import com.rehand.domain.ReportStatus;
import com.rehand.dto.PageNav;
import com.rehand.exception.BusinessRuleException;
import com.rehand.service.AppUserDetails;
import com.rehand.service.ReportService;

/**
 * The report queue: list with a status filter (OPEN by default, oldest first), detail page with the target
 * and the four outcomes (dismiss, resolve, resolve and remove the listing, resolve and ban the member).
 */
@Controller
public class AdminReportController {

    private final ReportService reportService;

    public AdminReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/admin/reports")
    public String list(@RequestParam(name = "status", required = false) String status,
                       @RequestParam(name = "page", defaultValue = "1") int page,
                       @AuthenticationPrincipal AppUserDetails me, Model model) {
        // no parameter: the open queue; status=all: every report
        ReportStatus filter = status == null ? ReportStatus.OPEN : AdminSupport.parse(ReportStatus.class, status);
        Page<Report> reports = reportService.list(me.getId(), filter, Math.max(page, 1) - 1);
        if (reports.getTotalPages() > 0 && reports.getNumber() >= reports.getTotalPages()) {
            reports = reportService.list(me.getId(), filter, reports.getTotalPages() - 1);
        }
        model.addAttribute("reports", reports);
        model.addAttribute("filter", filter);
        model.addAttribute("statuses", List.of(ReportStatus.values()));
        model.addAttribute("pageWindow", PageNav.window(reports.getNumber() + 1, reports.getTotalPages()));
        model.addAttribute("pageBase", "/admin/reports?status=" + (filter == null ? "all" : filter.name()) + "&");
        return "admin/reports";
    }

    @GetMapping("/admin/reports/{id:\\d+}")
    public String detail(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        Report report = reportService.detail(me.getId(), id);
        model.addAttribute("report", report);
        model.addAttribute("otherOpen", report.isOpen() ? reportService.otherOpenCount(report) : 0L);
        model.addAttribute("meId", me.getId());
        return "admin/report";
    }

    @PostMapping("/admin/reports/{id:\\d+}/dismiss")
    public String dismiss(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            reportService.dismiss(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, "Report #" + id + " was dismissed.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return "redirect:/admin/reports/" + id;
    }

    @PostMapping("/admin/reports/{id:\\d+}/resolve")
    public String resolve(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            reportService.resolve(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, "Report #" + id + " was marked as resolved.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return "redirect:/admin/reports/" + id;
    }

    @PostMapping("/admin/reports/{id:\\d+}/remove-listing")
    public String removeListing(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                                RedirectAttributes redirect) {
        try {
            reportService.resolveAndRemoveListing(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS,
                    "Report #" + id + " was resolved: the listing was removed and the seller was told.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return "redirect:/admin/reports/" + id;
    }

    @PostMapping("/admin/reports/{id:\\d+}/ban")
    public String ban(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            int hidden = reportService.resolveAndBan(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, "Report #" + id + " was resolved: the member was banned"
                    + (hidden == 0 ? "." : " and " + hidden + (hidden == 1 ? " listing was" : " listings were") + " hidden."));
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return "redirect:/admin/reports/" + id;
    }
}
