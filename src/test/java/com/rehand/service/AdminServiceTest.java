package com.rehand.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import com.rehand.domain.Category;
import com.rehand.domain.Listing;
import com.rehand.domain.NotificationType;
import com.rehand.domain.OrderStatus;
import com.rehand.domain.Report;
import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.dto.AdminCategoryRow;
import com.rehand.dto.CategoryForm;
import com.rehand.dto.DashboardView;
import com.rehand.exception.BusinessRuleException;
import com.rehand.repository.AdminListingRepository;
import com.rehand.repository.AdminOrderRepository;
import com.rehand.repository.AdminUserRepository;
import com.rehand.repository.CategoryRepository;
import com.rehand.repository.ReportRepository;
import com.rehand.repository.UserRepository;

/** Plain JUnit and Mockito: admin checks, user and listing moderation, categories and statistics. */
class AdminServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long MEMBER_ID = 3L;

    private UserRepository users;
    private AdminUserRepository adminUsers;
    private AdminListingRepository adminListings;
    private AdminOrderRepository adminOrders;
    private ReportRepository reports;
    private CategoryRepository categories;
    private UserService userService;
    private ListingService listingService;
    private NotificationService notifications;
    private AdminService service;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        adminUsers = mock(AdminUserRepository.class);
        adminListings = mock(AdminListingRepository.class);
        adminOrders = mock(AdminOrderRepository.class);
        reports = mock(ReportRepository.class);
        categories = mock(CategoryRepository.class);
        userService = mock(UserService.class);
        listingService = mock(ListingService.class);
        notifications = mock(NotificationService.class);
        service = new AdminService(users, adminUsers, adminListings, adminOrders, reports, categories,
                userService, listingService, notifications);

        user(ADMIN_ID).setRole(Role.ADMIN);
        user(MEMBER_ID);
        when(categories.findBySlug(anyString())).thenReturn(Optional.empty());
        when(categories.save(any(Category.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private User user(long id) {
        User u = new User();
        ReflectionTestUtils.setField(u, "id", id);
        u.setUsername("user" + id);
        when(users.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private Category category(long id, String name, Category parent) {
        Category c = new Category();
        ReflectionTestUtils.setField(c, "id", id);
        c.setName(name);
        c.setSlug(AdminService.slugify(name));
        c.setParent(parent);
        if (parent != null) {
            parent.getChildren().add(c);
        }
        when(categories.findById(id)).thenReturn(Optional.of(c));
        return c;
    }

    private static CategoryForm form(String name, String slug, Long parentId) {
        CategoryForm f = new CategoryForm();
        f.setName(name);
        f.setSlug(slug);
        f.setParentId(parentId);
        f.setSortOrder(3);
        return f;
    }

    // ------------------------------------------------------------ access

    @Test
    void membersAreDenied() {
        assertThatThrownBy(() -> service.requireAdmin(MEMBER_ID)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.requireAdmin(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.banUser(MEMBER_ID, ADMIN_ID)).isInstanceOf(AccessDeniedException.class);
        assertThat(service.requireAdmin(ADMIN_ID).isAdmin()).isTrue();
    }

    // ------------------------------------------------------------ users

    @Test
    void banGoesThroughUserServiceAndHidesListings() {
        when(listingService.hideAllActiveOf(MEMBER_ID)).thenReturn(4);
        assertThat(service.banUser(ADMIN_ID, MEMBER_ID)).isEqualTo(4);
        verify(userService).ban(MEMBER_ID);
    }

    @Test
    void adminCannotBanOrDemoteThemselves() {
        assertThatThrownBy(() -> service.banUser(ADMIN_ID, ADMIN_ID)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> service.changeRole(ADMIN_ID, ADMIN_ID, Role.MEMBER)).isInstanceOf(BusinessRuleException.class);
        verify(userService, never()).ban(ADMIN_ID);
    }

    @Test
    void roleChangeAndUnbanGoThroughUserService() {
        service.changeRole(ADMIN_ID, MEMBER_ID, Role.ADMIN);
        verify(userService).changeRole(MEMBER_ID, Role.ADMIN);
        service.unbanUser(ADMIN_ID, MEMBER_ID);
        verify(userService).unban(MEMBER_ID);
    }

    // ------------------------------------------------------------ listings

    @Test
    void removeListingNotifiesTheSeller() {
        User seller = user(2L);
        Listing listing = new Listing();
        listing.setSeller(seller);
        listing.setTitle("Court sneakers");
        when(listingService.delete(1003L, ADMIN_ID, true)).thenReturn(listing);

        service.removeListing(ADMIN_ID, 1003L);

        verify(notifications).notify(eq(seller), eq(NotificationType.LISTING_REMOVED), anyString(), eq("/my/listings"));
    }

    // ------------------------------------------------------------ categories

    @Test
    void slugIsMadeFromTheName() {
        assertThat(AdminService.slugify("Women's coats & jackets")).isEqualTo("womens-coats-and-jackets");
        assertThat(AdminService.slugify("Šiaurės  žvejyba!")).isEqualTo("siaures-zvejyba");
        assertThat(AdminService.slugify("!!!")).isEqualTo("category");
    }

    @Test
    void createWithBlankSlugGetsAUniqueOne() {
        Category taken = category(13L, "Shoes", null);
        when(categories.findBySlug("shoes")).thenReturn(Optional.of(taken));
        Category c = service.createCategory(ADMIN_ID, form("Shoes", null, null));
        assertThat(c.getSlug()).isEqualTo("shoes-2");
        assertThat(c.getSortOrder()).isEqualTo(3);
    }

    @Test
    void explicitSlugThatIsTakenIsRefused() {
        Category taken = category(13L, "Shoes", null);
        when(categories.findBySlug("shoes")).thenReturn(Optional.of(taken));
        assertThatThrownBy(() -> service.createCategory(ADMIN_ID, form("Footwear", "shoes", null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void treeHasAtMostThreeLevels() {
        Category top = category(1L, "Clothing", null);
        Category mid = category(13L, "Shoes", top);
        category(130L, "Boots", mid);
        assertThat(service.createCategory(ADMIN_ID, form("Sneakers", null, 13L)).getParent()).isSameAs(mid);
        assertThatThrownBy(() -> service.createCategory(ADMIN_ID, form("Winter boots", null, 130L)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void categoryWithListingsGetsNoChildren() {
        category(13L, "Shoes", null);
        when(adminListings.countByCategoryId(13L)).thenReturn(5L);
        assertThatThrownBy(() -> service.createCategory(ADMIN_ID, form("Boots", null, 13L)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void categoryCannotMoveInsideItself() {
        Category top = category(1L, "Clothing", null);
        category(13L, "Shoes", top);
        assertThatThrownBy(() -> service.updateCategory(ADMIN_ID, 1L, form("Clothing", null, 13L)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deleteIsRefusedWithListingsOrChildren() {
        Category top = category(1L, "Clothing", null);
        category(13L, "Shoes", top);
        assertThatThrownBy(() -> service.deleteCategory(ADMIN_ID, 1L)).isInstanceOf(BusinessRuleException.class);
        when(adminListings.countByCategoryId(13L)).thenReturn(1L);
        assertThatThrownBy(() -> service.deleteCategory(ADMIN_ID, 13L)).isInstanceOf(BusinessRuleException.class);
        when(adminListings.countByCategoryId(13L)).thenReturn(0L);
        assertThat(service.deleteCategory(ADMIN_ID, 13L)).isEqualTo("Shoes");
    }

    @Test
    void rowsAreInTreeOrderWithDepth() {
        Category top = category(1L, "Clothing", null);
        Category shoes = category(13L, "Shoes", top);
        Category books = category(4L, "Books", null);
        when(categories.findAll(any(Sort.class))).thenReturn(List.of(top, books, shoes));
        List<Object[]> counts = new ArrayList<>();
        counts.add(new Object[] {13L, 2L});
        when(adminListings.countPerCategory()).thenReturn(counts);

        List<AdminCategoryRow> rows = service.categoryRows(ADMIN_ID);

        assertThat(rows).hasSize(3);
        assertThat(rows.get(1).getName()).isEqualTo("Shoes");
        assertThat(rows.get(1).getDepth()).isEqualTo(1);
        assertThat(rows.get(1).getListingCount()).isEqualTo(2L);
        assertThat(rows.get(0).isDeletable()).isFalse();
        assertThat(rows.get(2).isDeletable()).isTrue();
    }

    // ------------------------------------------------------------ dashboard

    @Test
    void dashboardCountsOrdersPerStatusAndRevenue() {
        List<Object[]> perStatus = new ArrayList<>();
        perStatus.add(new Object[] {OrderStatus.COMPLETED, 3L});
        perStatus.add(new Object[] {OrderStatus.PAID, 1L});
        when(adminOrders.countPerStatusSince(any(LocalDateTime.class))).thenReturn(perStatus);
        when(adminOrders.completedVolumeSince(any(LocalDateTime.class))).thenReturn(new BigDecimal("52.00"));
        when(adminOrders.countCompletedSince(any(LocalDateTime.class))).thenReturn(3L);
        when(adminOrders.findRecent(any(Pageable.class))).thenReturn(List.of());
        when(reports.findByStatuses(any(), any(Pageable.class))).thenReturn(new PageImpl<Report>(List.of()));

        DashboardView view = service.dashboard(ADMIN_ID, "bogus");

        assertThat(view.getPeriod()).isEqualTo("all");
        assertThat(view.getOrders()).isEqualTo(4L);
        assertThat(view.getOrderBars()).hasSize(OrderStatus.values().length);
        assertThat(view.getOrderBars().get(OrderStatus.COMPLETED.ordinal()).getWidthClass()).isEqualTo("bar--w100");
        assertThat(view.getAverageCompleted()).isEqualByComparingTo(new BigDecimal("17.33"));
    }

    @Test
    void periodsStartAtTheRightTime() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 6, 12, 0);
        assertThat(AdminService.since("7d", now)).isEqualTo(now.minusDays(7));
        assertThat(AdminService.since("all", now).getYear()).isEqualTo(2000);
    }
}
