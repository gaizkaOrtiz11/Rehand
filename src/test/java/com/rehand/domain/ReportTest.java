package com.rehand.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.exception.BusinessRuleException;

/** Rules of {@link Report}: targets, details length and the OPEN to DISMISSED / ACTION_TAKEN flow. */
class ReportTest {

    private User reporter;
    private User seller;
    private User admin;
    private Listing listing;

    @BeforeEach
    void setUp() {
        reporter = user(2L);
        seller = user(3L);
        admin = user(1L);
        admin.setRole(Role.ADMIN);
        listing = new Listing();
        ReflectionTestUtils.setField(listing, "id", 1011L);
        listing.setSeller(seller);
    }

    private static User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("user" + id);
        return u;
    }

    @Test
    void reportAboutListingStartsOpen() {
        Report r = Report.aboutListing(reporter, listing, ReportReason.FRAUD, "  Asks for payment outside the app. ");
        assertThat(r.isOpen()).isTrue();
        assertThat(r.isAboutListing()).isTrue();
        assertThat(r.getDetails()).isEqualTo("Asks for payment outside the app.");
        assertThat(r.getTargetUser()).isSameAs(seller);
    }

    @Test
    void ownListingAndSelfCannotBeReported() {
        assertThatThrownBy(() -> Report.aboutListing(seller, listing, ReportReason.SPAM, null))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> Report.aboutUser(reporter, reporter, ReportReason.SPAM, null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void reasonIsRequiredAndDetailsAreLimited() {
        assertThatThrownBy(() -> Report.aboutUser(reporter, seller, null, null)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> Report.aboutUser(reporter, seller, ReportReason.OTHER, "x".repeat(501)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void adminDismissesOnce() {
        Report r = Report.aboutUser(reporter, seller, ReportReason.SPAM, null);
        r.dismiss(admin);
        assertThat(r.getStatus()).isEqualTo(ReportStatus.DISMISSED);
        assertThat(r.getHandledBy()).isSameAs(admin);
        assertThat(r.getResolvedAt()).isNotNull();
        assertThatThrownBy(() -> r.resolve(admin)).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void onlyAdminsHandleReports() {
        Report r = Report.aboutUser(reporter, seller, ReportReason.SPAM, null);
        assertThatThrownBy(() -> r.resolve(reporter)).isInstanceOf(BusinessRuleException.class);
        r.resolve(admin);
        assertThat(r.getStatus()).isEqualTo(ReportStatus.ACTION_TAKEN);
    }
}
