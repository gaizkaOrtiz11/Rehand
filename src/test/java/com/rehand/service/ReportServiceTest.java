package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.Report;
import com.rehand.domain.ReportReason;
import com.rehand.domain.ReportStatus;
import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.dto.ReportForm;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.ListingRepository;
import com.rehand.repository.ReportRepository;
import com.rehand.repository.UserRepository;

/** Plain JUnit and Mockito: filing and handling reports in {@link ReportService}. */
class ReportServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long REPORTER_ID = 2L;
    private static final long SELLER_ID = 3L;
    private static final long LISTING_ID = 1011L;
    private static final long REPORT_ID = 9500L;

    private ReportRepository reports;
    private ListingRepository listings;
    private UserRepository users;
    private AdminService adminService;
    private ReportService service;
    private User admin;
    private User reporter;
    private User seller;
    private Listing listing;

    @BeforeEach
    void setUp() {
        reports = mock(ReportRepository.class);
        listings = mock(ListingRepository.class);
        users = mock(UserRepository.class);
        adminService = mock(AdminService.class);
        service = new ReportService(reports, listings, users, adminService);

        admin = user(ADMIN_ID);
        admin.setRole(Role.ADMIN);
        reporter = user(REPORTER_ID);
        seller = user(SELLER_ID);
        listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", LISTING_ID);
        listing.setSeller(seller);
        listing.setStatus(ListingStatus.ACTIVE);
        when(listings.findDetailById(LISTING_ID)).thenReturn(Optional.of(listing));
        when(adminService.requireAdmin(ADMIN_ID)).thenReturn(admin);
        when(reports.save(any(Report.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("user" + id);
        when(users.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private static ReportForm listingForm() {
        ReportForm f = new ReportForm();
        f.setListingId(LISTING_ID);
        f.setReason(ReportReason.FRAUD);
        f.setDetails("Asks to pay outside the app");
        return f;
    }

    private Report openReportAboutListing() {
        Report r = Report.aboutListing(reporter, listing, ReportReason.FRAUD, null);
        ReflectionTestUtils.setField(r, "id", REPORT_ID);
        when(reports.findByIdForUpdate(REPORT_ID)).thenReturn(Optional.of(r));
        when(reports.findDetailById(REPORT_ID)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void memberReportsListing() {
        Report r = service.report(REPORTER_ID, listingForm());
        assertThat(r.getListing()).isSameAs(listing);
        assertThat(r.getStatus()).isEqualTo(ReportStatus.OPEN);
    }

    @Test
    void secondOpenReportOnSameListingIsRefused() {
        when(reports.existsByReporterIdAndListingIdAndStatus(REPORTER_ID, LISTING_ID, ReportStatus.OPEN)).thenReturn(true);
        assertThatThrownBy(() -> service.report(REPORTER_ID, listingForm())).isInstanceOf(BusinessRuleException.class);
        verify(reports, never()).save(any(Report.class));
    }

    @Test
    void removedListingCannotBeReported() {
        listing.setStatus(ListingStatus.REMOVED);
        assertThatThrownBy(() -> service.report(REPORTER_ID, listingForm())).isInstanceOf(NotFoundException.class);
    }

    @Test
    void sellerCannotReportOwnListing() {
        assertThatThrownBy(() -> service.report(SELLER_ID, listingForm())).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void exactlyOneTargetIsNeeded() {
        ReportForm both = listingForm();
        both.setUserId(SELLER_ID);
        assertThatThrownBy(() -> service.report(REPORTER_ID, both)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void memberReportsAnotherMemberButNotThemselves() {
        ReportForm f = new ReportForm();
        f.setUserId(SELLER_ID);
        f.setReason(ReportReason.SPAM);
        assertThat(service.report(REPORTER_ID, f).getReportedUser()).isSameAs(seller);
        ReportForm self = new ReportForm();
        self.setUserId(REPORTER_ID);
        self.setReason(ReportReason.SPAM);
        assertThatThrownBy(() -> service.report(REPORTER_ID, self)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void resolveAndRemoveListingClosesTheOtherOpenReports() {
        Report r = openReportAboutListing();
        Report other = Report.aboutListing(user(7L), listing, ReportReason.SPAM, null);
        when(reports.findOpenAboutListing(LISTING_ID, REPORT_ID)).thenReturn(List.of(other));

        service.resolveAndRemoveListing(ADMIN_ID, REPORT_ID);

        verify(adminService).removeListing(ADMIN_ID, LISTING_ID);
        assertThat(r.getStatus()).isEqualTo(ReportStatus.ACTION_TAKEN);
        assertThat(other.getStatus()).isEqualTo(ReportStatus.ACTION_TAKEN);
    }

    @Test
    void resolveAndBanBansTheSellerOfTheListing() {
        Report r = openReportAboutListing();
        when(reports.findOpenAboutUser(SELLER_ID, REPORT_ID)).thenReturn(List.of());
        when(adminService.banUser(ADMIN_ID, SELLER_ID)).thenReturn(2);

        assertThat(service.resolveAndBan(ADMIN_ID, REPORT_ID)).isEqualTo(2);
        assertThat(r.getStatus()).isEqualTo(ReportStatus.ACTION_TAKEN);
    }

    @Test
    void handledReportCannotBeHandledAgain() {
        Report r = openReportAboutListing();
        service.dismiss(ADMIN_ID, REPORT_ID);
        assertThat(r.getStatus()).isEqualTo(ReportStatus.DISMISSED);
        assertThatThrownBy(() -> service.resolve(ADMIN_ID, REPORT_ID)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void userReportCannotRemoveAListing() {
        Report r = Report.aboutUser(reporter, seller, ReportReason.SPAM, null);
        ReflectionTestUtils.setField(r, "id", REPORT_ID);
        when(reports.findByIdForUpdate(REPORT_ID)).thenReturn(Optional.of(r));
        when(reports.findDetailById(REPORT_ID)).thenReturn(Optional.of(r));
        assertThatThrownBy(() -> service.resolveAndRemoveListing(ADMIN_ID, REPORT_ID))
                .isInstanceOf(BusinessRuleException.class);
    }
}
