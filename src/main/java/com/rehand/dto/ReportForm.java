package com.rehand.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.rehand.domain.Report;
import com.rehand.domain.ReportReason;

/**
 * "Report" form of the listing page and the seller page. Exactly one target travels in a hidden field:
 * {@code listingId} or {@code userId}.
 */
public class ReportForm {

    private Long listingId;

    private Long userId;

    @NotNull(message = "Choose a reason for the report.")
    private ReportReason reason;

    @Size(max = Report.DETAILS_MAX, message = "The details can have at most 500 characters.")
    private String details;

    /** Bean Validation: one target, not both and not none. */
    @AssertTrue(message = "Report either a listing or a member.")
    public boolean isOneTarget() {
        return (listingId == null) != (userId == null);
    }

    public Long getListingId() {
        return listingId;
    }

    public void setListingId(Long listingId) {
        this.listingId = listingId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public ReportReason getReason() {
        return reason;
    }

    public void setReason(ReportReason reason) {
        this.reason = reason;
    }

    public String getDetails() {
        return details;
    }

    public void setDetails(String details) {
        this.details = FormText.trimToNull(details == null ? null : details.replace("\r\n", "\n"));
    }
}
