package com.rehand.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.rehand.exception.BusinessRuleException;

/**
 * A complaint about a listing or a member (table {@code reports}). Exactly one target is set here
 * (the CHECK in schema.sql only demands at least one). Status flow: OPEN to DISMISSED (no action) or
 * OPEN to ACTION_TAKEN (resolved, possibly with the listing removed or the user banned); both stamp
 * {@code resolvedAt} and the admin in {@code handledBy}. The app calls ACTION_TAKEN "Resolved".
 */
@Entity
@Table(name = "reports")
public class Report {

    public static final int DETAILS_MAX = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "listing_id")
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reported_user_id")
    private User reportedUser;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reason", nullable = false, length = 20)
    private ReportReason reason;

    @Column(name = "details", length = 1000)
    private String details;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 15)
    private ReportStatus status = ReportStatus.OPEN;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "handled_by")
    private User handledBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    protected Report() {
        // required by JPA
    }

    private Report(User reporter, Listing listing, User reportedUser, ReportReason reason, String details) {
        this.reporter = Objects.requireNonNull(reporter, "reporter");
        if (reason == null) {
            throw new BusinessRuleException("Choose a reason.");
        }
        String text = details == null ? null : details.trim();
        if (text != null && text.isEmpty()) {
            text = null;
        }
        if (text != null && text.length() > DETAILS_MAX) {
            throw new BusinessRuleException("The details can be at most " + DETAILS_MAX + " characters.");
        }
        this.listing = listing;
        this.reportedUser = reportedUser;
        this.reason = reason;
        this.details = text;
        this.status = ReportStatus.OPEN;
        this.createdAt = LocalDateTime.now();
    }

    /** A report about a listing. Members cannot report their own listing. */
    public static Report aboutListing(User reporter, Listing listing, ReportReason reason, String details) {
        Objects.requireNonNull(listing, "listing");
        if (reporter != null && listing.isOwnedBy(reporter.getId())) {
            throw new BusinessRuleException("You cannot report your own listing.");
        }
        return new Report(reporter, listing, null, reason, details);
    }

    /** A report about a member. Members cannot report themselves. */
    public static Report aboutUser(User reporter, User reported, ReportReason reason, String details) {
        Objects.requireNonNull(reported, "reported");
        if (reporter != null && reporter.getId() != null && reporter.getId().equals(reported.getId())) {
            throw new BusinessRuleException("You cannot report yourself.");
        }
        return new Report(reporter, null, reported, reason, details);
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    // ------------------------------------------------------------ state machine

    /** OPEN to DISMISSED: the admin found nothing to act on. */
    public void dismiss(User admin) {
        close(admin, ReportStatus.DISMISSED);
    }

    /** OPEN to ACTION_TAKEN: the admin resolved it (with or without removing the listing or banning the user). */
    public void resolve(User admin) {
        close(admin, ReportStatus.ACTION_TAKEN);
    }

    private void close(User admin, ReportStatus outcome) {
        if (admin == null || !admin.isAdmin()) {
            throw new BusinessRuleException("Only an administrator can handle reports.");
        }
        if (status != ReportStatus.OPEN) {
            throw new BusinessRuleException("This report has already been handled.");
        }
        this.status = outcome;
        this.handledBy = admin;
        this.resolvedAt = LocalDateTime.now();
    }

    public boolean isOpen() {
        return status == ReportStatus.OPEN;
    }

    public boolean isAboutListing() {
        return listing != null;
    }

    /** The member behind the target: the reported user, or the seller of the reported listing. */
    public User getTargetUser() {
        return listing != null ? listing.getSeller() : reportedUser;
    }

    // ------------------------------------------------------------ getters

    public Long getId() {
        return id;
    }

    public User getReporter() {
        return reporter;
    }

    public Listing getListing() {
        return listing;
    }

    public User getReportedUser() {
        return reportedUser;
    }

    public ReportReason getReason() {
        return reason;
    }

    public String getDetails() {
        return details;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public User getHandledBy() {
        return handledBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getResolvedAt() {
        return resolvedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Report other)) {
            return false;
        }
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
