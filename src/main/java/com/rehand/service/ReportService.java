package com.rehand.service;

import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.Report;
import com.rehand.domain.ReportStatus;
import com.rehand.domain.User;
import com.rehand.dto.ReportForm;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.ReportRepository;
import com.rehand.repository.UserRepository;

/**
 * Reports: members report a listing or a member, admins handle them. Outcomes:
 * <ul>
 *   <li>Dismiss: DISMISSED, nothing else changes.</li>
 *   <li>Resolve: ACTION_TAKEN (the admin dealt with it outside the app, for example a warning).</li>
 *   <li>Resolve and remove the listing (use case "Remove listing" extends "Resolve report").</li>
 *   <li>Resolve and ban the member (use case "Ban user" extends "Resolve report").</li>
 * </ul>
 * When the listing is removed or the member banned, the other OPEN reports about the same target are
 * resolved too, so the queue does not keep reports whose problem is gone.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    public static final int PAGE_SIZE = 20;

    private final ReportRepository reportRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final AdminService adminService;

    public ReportService(ReportRepository reportRepository,
                         ListingRepository listingRepository,
                         UserRepository userRepository,
                         AdminService adminService) {
        this.reportRepository = reportRepository;
        this.listingRepository = listingRepository;
        this.userRepository = userRepository;
        this.adminService = adminService;
    }

    // ================================================================ members

    /**
     * Files a report about a listing or a member.
     *
     * @throws BusinessRuleException own listing, yourself, already an open report on the same target,
     *                               bad reason or details
     * @throws NotFoundException     the target does not exist or is not visible
     */
    @Transactional
    public Report report(Long reporterId, ReportForm form) {
        User reporter = userRepository.findById(reporterId)
                .orElseThrow(() -> new NotFoundException("User not found: " + reporterId));
        if (reporter.isBanned()) {
            throw new BusinessRuleException("This account cannot send reports.");
        }
        if ((form.getListingId() == null) == (form.getUserId() == null)) {
            throw new BusinessRuleException("Report either a listing or a member.");
        }
        Report report;
        if (form.getListingId() != null) {
            Listing listing = listingRepository.findDetailById(form.getListingId())
                    .filter(l -> l.getStatus() != ListingStatus.REMOVED)
                    .orElseThrow(() -> new NotFoundException("Listing not found: " + form.getListingId()));
            if (reportRepository.existsByReporterIdAndListingIdAndStatus(reporterId, listing.getId(), ReportStatus.OPEN)) {
                throw new BusinessRuleException("You already reported this listing. An administrator will look at it soon.");
            }
            report = Report.aboutListing(reporter, listing, form.getReason(), form.getDetails());
        } else {
            User target = userRepository.findById(form.getUserId())
                    .filter(u -> !u.isBanned())
                    .orElseThrow(() -> new NotFoundException("User not found: " + form.getUserId()));
            if (reportRepository.existsByReporterIdAndReportedUserIdAndStatus(reporterId, target.getId(), ReportStatus.OPEN)) {
                throw new BusinessRuleException("You already reported this member. An administrator will look at it soon.");
            }
            report = Report.aboutUser(reporter, target, form.getReason(), form.getDetails());
        }
        return reportRepository.save(report);
    }

    /** The reports a member sent, newest first, 20 per page. */
    public Page<Report> sentBy(Long reporterId, int pageIndex) {
        return reportRepository.findSentBy(reporterId, newestFirst(pageIndex));
    }

    // ================================================================ admin

    /** The admin queue: one status, or every status when null. */
    public Page<Report> list(Long actorId, ReportStatus status, int pageIndex) {
        adminService.requireAdmin(actorId);
        Collection<ReportStatus> statuses = status == null ? List.of(ReportStatus.values()) : List.of(status);
        Pageable pageable = status == ReportStatus.OPEN
                ? PageRequest.of(Math.max(pageIndex, 0), PAGE_SIZE, Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id")))
                : newestFirst(pageIndex);
        return reportRepository.findByStatuses(statuses, pageable);
    }

    /** Number of OPEN reports (badge of the admin navigation). */
    public long openCount() {
        return reportRepository.countByStatus(ReportStatus.OPEN);
    }

    /** One report with its targets, the reporter, the handler and the cover photo of a reported listing. */
    public Report detail(Long actorId, Long reportId) {
        adminService.requireAdmin(actorId);
        Report report = reportRepository.findDetailById(reportId)
                .orElseThrow(() -> new NotFoundException("Report not found: " + reportId));
        if (report.getListing() != null) {
            report.getListing().getFirstPhotoUrl();
            report.getListing().getCategory().getName();
        }
        return report;
    }

    /** Other OPEN reports about the same target (shown on the detail page). */
    public long otherOpenCount(Report report) {
        if (report.getListing() != null) {
            return reportRepository.findOpenAboutListing(report.getListing().getId(), report.getId()).size();
        }
        return reportRepository.findOpenAboutUser(report.getReportedUser().getId(), report.getId()).size();
    }

    @Transactional
    public Report dismiss(Long actorId, Long reportId) {
        User admin = adminService.requireAdmin(actorId);
        Report report = lockOpen(reportId);
        report.dismiss(admin);
        return report;
    }

    @Transactional
    public Report resolve(Long actorId, Long reportId) {
        User admin = adminService.requireAdmin(actorId);
        Report report = lockOpen(reportId);
        report.resolve(admin);
        return report;
    }

    /** Resolves the report and removes the reported listing (the seller is notified). */
    @Transactional
    public Report resolveAndRemoveListing(Long actorId, Long reportId) {
        User admin = adminService.requireAdmin(actorId);
        Report report = lockOpen(reportId);
        if (report.getListing() == null) {
            throw new BusinessRuleException("This report is about a member, not a listing.");
        }
        Long listingId = report.getListing().getId();
        adminService.removeListing(admin.getId(), listingId);
        report.resolve(admin);
        for (Report other : reportRepository.findOpenAboutListing(listingId, report.getId())) {
            other.resolve(admin);
        }
        return report;
    }

    /**
     * Resolves the report and bans the member behind it (the reported member, or the seller of the reported
     * listing). Their active listings are hidden.
     *
     * @return the number of listings hidden
     */
    @Transactional
    public int resolveAndBan(Long actorId, Long reportId) {
        User admin = adminService.requireAdmin(actorId);
        Report report = lockOpen(reportId);
        User target = report.getTargetUser();
        int hidden = adminService.banUser(admin.getId(), target.getId());
        report.resolve(admin);
        for (Report other : reportRepository.findOpenAboutUser(target.getId(), report.getId())) {
            other.resolve(admin);
        }
        return hidden;
    }

    /** Loads the report with a row lock and checks that it is still OPEN. */
    private Report lockOpen(Long reportId) {
        reportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new NotFoundException("Report not found: " + reportId));
        Report report = reportRepository.findDetailById(reportId)
                .orElseThrow(() -> new NotFoundException("Report not found: " + reportId));
        if (!report.isOpen()) {
            throw new BusinessRuleException("This report has already been handled.");
        }
        return report;
    }

    private static Pageable newestFirst(int pageIndex) {
        return PageRequest.of(Math.max(pageIndex, 0), PAGE_SIZE,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    }
}
