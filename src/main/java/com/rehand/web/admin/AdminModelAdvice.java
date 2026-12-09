package com.rehand.web.admin;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.rehand.service.ReportService;

/** Adds the number of OPEN reports to every admin page (badge in the admin navigation). */
@ControllerAdvice(basePackages = "com.rehand.web.admin")
public class AdminModelAdvice {

    private final ReportService reportService;

    public AdminModelAdvice(ReportService reportService) {
        this.reportService = reportService;
    }

    @ModelAttribute("adminOpenReports")
    public long openReports() {
        return reportService.openCount();
    }
}
