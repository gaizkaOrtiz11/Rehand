package com.rehand.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rehand.domain.Category;
import com.rehand.domain.Listing;
import com.rehand.domain.ListingStatus;
import com.rehand.domain.NotificationType;
import com.rehand.domain.OrderStatus;
import com.rehand.domain.ReportStatus;
import com.rehand.domain.Role;
import com.rehand.domain.User;
import com.rehand.domain.UserStatus;
import com.rehand.dto.AdminCategoryRow;
import com.rehand.dto.CategoryForm;
import com.rehand.dto.DashboardView;
import com.rehand.dto.StatusBar;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.repository.AdminListingRepository;
import com.rehand.repository.AdminOrderRepository;
import com.rehand.repository.AdminUserRepository;
import com.rehand.repository.CategoryRepository;
import com.rehand.repository.ReportRepository;
import com.rehand.repository.UserRepository;

/**
 * The admin area: dashboard statistics, user management (ban, unban, role), listing moderation
 * (remove, restore) and the category tree (create, edit, delete). Every method that changes data
 * receives the acting user's id and checks that it is an admin, on top of the URL rule in SecurityConfig.
 * Bans and role changes go through {@link UserService} and listing changes through {@link ListingService},
 * so the rules (and any session handling added there) live in one place.
 */
@Service
@Transactional(readOnly = true)
public class AdminService {

    public static final int PAGE_SIZE = 20;
    public static final int MAX_DEPTH = 2; // 0-based: three levels
    public static final List<String> PERIODS = List.of("7d", "30d", "365d", "all");

    private final UserRepository userRepository;
    private final AdminUserRepository adminUsers;
    private final AdminListingRepository adminListings;
    private final AdminOrderRepository adminOrders;
    private final ReportRepository reportRepository;
    private final CategoryRepository categoryRepository;
    private final UserService userService;
    private final ListingService listingService;
    private final NotificationService notificationService;

    public AdminService(UserRepository userRepository,
                        AdminUserRepository adminUsers,
                        AdminListingRepository adminListings,
                        AdminOrderRepository adminOrders,
                        ReportRepository reportRepository,
                        CategoryRepository categoryRepository,
                        UserService userService,
                        ListingService listingService,
                        NotificationService notificationService) {
        this.userRepository = userRepository;
        this.adminUsers = adminUsers;
        this.adminListings = adminListings;
        this.adminOrders = adminOrders;
        this.reportRepository = reportRepository;
        this.categoryRepository = categoryRepository;
        this.userService = userService;
        this.listingService = listingService;
        this.notificationService = notificationService;
    }

    // ================================================================ access

    /** The acting admin. Anyone else gets an AccessDeniedException (403), even if the URL rule was bypassed. */
    public User requireAdmin(Long actorId) {
        User actor = actorId == null ? null : userRepository.findById(actorId).orElse(null);
        if (actor == null || !actor.isAdmin() || actor.isBanned()) {
            throw new AccessDeniedException("Administrators only.");
        }
        return actor;
    }

    // ================================================================ dashboard

    /** Counters, orders per status (bar chart), completed volume and the newest activity. */
    public DashboardView dashboard(Long actorId, String period) {
        requireAdmin(actorId);
        String p = period != null && PERIODS.contains(period) ? period : "all";
        LocalDateTime since = since(p, LocalDateTime.now());

        Map<OrderStatus, Long> perStatus = new EnumMap<>(OrderStatus.class);
        for (Object[] row : adminOrders.countPerStatusSince(since)) {
            perStatus.put((OrderStatus) row[0], ((Number) row[1]).longValue());
        }
        long max = 0;
        long total = 0;
        for (long c : perStatus.values()) {
            max = Math.max(max, c);
            total += c;
        }
        List<StatusBar> bars = new ArrayList<>();
        for (OrderStatus s : OrderStatus.values()) {
            bars.add(new StatusBar(s.name(), perStatus.getOrDefault(s, 0L), max));
        }
        BigDecimal revenue = adminOrders.completedVolumeSince(since);

        return new DashboardView(p,
                adminUsers.count(),
                adminUsers.countByStatus(UserStatus.BANNED),
                adminListings.countByStatus(ListingStatus.ACTIVE),
                reportRepository.countByStatus(ReportStatus.OPEN),
                total,
                revenue == null ? BigDecimal.ZERO.setScale(2) : revenue,
                adminOrders.countCompletedSince(since),
                bars,
                adminOrders.findRecent(PageRequest.of(0, 5)),
                adminUsers.findTop5ByOrderByCreatedAtDescIdDesc(),
                reportRepository.findByStatuses(List.of(ReportStatus.OPEN),
                        PageRequest.of(0, 5, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))).getContent());
    }

    /** Start of the period ("all" means since 2000). */
    static LocalDateTime since(String period, LocalDateTime now) {
        return switch (period) {
            case "7d" -> now.minusDays(7);
            case "30d" -> now.minusDays(30);
            case "365d" -> now.minusDays(365);
            default -> LocalDateTime.of(2000, 1, 1, 0, 0);
        };
    }

    // ================================================================ users

    /** Users matching the search (e-mail or username), status and role filters (null means all), 20 per page. */
    public Page<User> users(Long actorId, String q, UserStatus status, Role role, int pageIndex) {
        requireAdmin(actorId);
        Collection<UserStatus> statuses = status == null ? List.of(UserStatus.values()) : List.of(status);
        Collection<Role> roles = role == null ? List.of(Role.values()) : List.of(role);
        Pageable pageable = PageRequest.of(Math.max(pageIndex, 0), PAGE_SIZE,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return adminUsers.search(ListingService.likePattern(q), statuses, roles, pageable);
    }

    /**
     * Bans a member and hides their ACTIVE listings (open offers on them are declined).
     *
     * @return the number of listings hidden
     */
    @Transactional
    public int banUser(Long actorId, Long userId) {
        User admin = requireAdmin(actorId);
        requireNotSelf(admin, userId, "You cannot ban yourself.");
        userService.ban(userId);
        return listingService.hideAllActiveOf(userId);
    }

    @Transactional
    public User unbanUser(Long actorId, Long userId) {
        User admin = requireAdmin(actorId);
        requireNotSelf(admin, userId, "You cannot change your own account here.");
        return userService.unban(userId);
    }

    @Transactional
    public User changeRole(Long actorId, Long userId, Role role) {
        User admin = requireAdmin(actorId);
        requireNotSelf(admin, userId, "You cannot change your own role.");
        return userService.changeRole(userId, role);
    }

    private static void requireNotSelf(User admin, Long userId, String message) {
        if (admin.getId().equals(userId)) {
            throw new BusinessRuleException(message);
        }
    }

    // ================================================================ listings

    /** Listings matching title or seller username, in one status or all, 20 per page, newest first. */
    public Page<Listing> listings(Long actorId, String q, ListingStatus status, int pageIndex) {
        requireAdmin(actorId);
        Collection<ListingStatus> statuses = status == null ? List.of(ListingStatus.values()) : List.of(status);
        Pageable pageable = PageRequest.of(Math.max(pageIndex, 0), PAGE_SIZE,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        return adminListings.search(ListingService.likePattern(q), statuses, pageable);
    }

    /**
     * Removes a listing (status REMOVED, open offers declined through ListingService) and tells the seller
     * with a LISTING_REMOVED notification. Sold and reserved listings cannot be removed.
     */
    @Transactional
    public Listing removeListing(Long actorId, Long listingId) {
        User admin = requireAdmin(actorId);
        Listing listing = listingService.delete(listingId, admin.getId(), true);
        notificationService.notify(listing.getSeller(), NotificationType.LISTING_REMOVED,
                "An administrator removed your listing \"" + listing.getTitle()
                        + "\" because it breaks the marketplace rules.", "/my/listings");
        return listing;
    }

    /** Puts a REMOVED listing back on sale. */
    @Transactional
    public Listing restoreListing(Long actorId, Long listingId) {
        requireAdmin(actorId);
        return listingService.restore(listingId);
    }

    // ================================================================ categories

    /** The whole tree as rows in display order (parent, then its children), with counts. */
    public List<AdminCategoryRow> categoryRows(Long actorId) {
        requireAdmin(actorId);
        List<Category> all = categoryRepository.findAll(Sort.by(Sort.Order.asc("sortOrder"), Sort.Order.asc("name")));
        Map<Long, Long> listingCounts = new HashMap<>();
        for (Object[] row : adminListings.countPerCategory()) {
            listingCounts.put((Long) row[0], ((Number) row[1]).longValue());
        }
        Map<Long, List<Category>> byParent = new HashMap<>();
        for (Category c : all) {
            long key = c.getParent() == null ? 0L : c.getParent().getId();
            byParent.computeIfAbsent(key, k -> new ArrayList<>()).add(c);
        }
        List<AdminCategoryRow> rows = new ArrayList<>();
        addRows(rows, byParent, listingCounts, 0L, null, 0);
        return rows;
    }

    private static void addRows(List<AdminCategoryRow> rows, Map<Long, List<Category>> byParent,
                                Map<Long, Long> counts, long parentKey, Long parentId, int depth) {
        List<Category> level = byParent.get(parentKey);
        if (level == null) {
            return;
        }
        for (Category c : level) {
            List<Category> children = byParent.getOrDefault(c.getId(), List.of());
            rows.add(new AdminCategoryRow(c.getId(), c.getName(), c.getSlug(), c.getSortOrder(), depth, parentId,
                    counts.getOrDefault(c.getId(), 0L), children.size()));
            addRows(rows, byParent, counts, c.getId(), c.getId(), depth + 1);
        }
    }

    /** The edit form filled with the category's current values. */
    public CategoryForm categoryForm(Long actorId, Long categoryId) {
        requireAdmin(actorId);
        Category c = requireCategory(categoryId);
        CategoryForm form = new CategoryForm();
        form.setName(c.getName());
        form.setSlug(c.getSlug());
        form.setParentId(c.getParent() == null ? null : c.getParent().getId());
        form.setSortOrder(c.getSortOrder());
        return form;
    }

    @Transactional
    public Category createCategory(Long actorId, CategoryForm form) {
        requireAdmin(actorId);
        Category parent = form.getParentId() == null ? null : requireParent(form.getParentId(), null, 0);
        Category c = new Category();
        apply(c, form, parent);
        return categoryRepository.save(c);
    }

    @Transactional
    public Category updateCategory(Long actorId, Long categoryId, CategoryForm form) {
        requireAdmin(actorId);
        Category c = requireCategory(categoryId);
        Category parent = form.getParentId() == null ? null : requireParent(form.getParentId(), c, height(c));
        apply(c, form, parent);
        return c;
    }

    /** Deletes a category that has no subcategories and no listings in any status. */
    @Transactional
    public String deleteCategory(Long actorId, Long categoryId) {
        requireAdmin(actorId);
        Category c = requireCategory(categoryId);
        if (!c.getChildren().isEmpty()) {
            throw new BusinessRuleException("\"" + c.getName() + "\" has subcategories. Delete or move them first.");
        }
        long listings = adminListings.countByCategoryId(categoryId);
        if (listings > 0) {
            throw new BusinessRuleException("\"" + c.getName() + "\" still has " + listings
                    + (listings == 1 ? " listing" : " listings") + " (in any status), so it cannot be deleted.");
        }
        String name = c.getName();
        categoryRepository.delete(c);
        return name;
    }

    private Category requireCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Category not found: " + id));
    }

    /**
     * Checks a chosen parent: it exists, is not the category itself or one of its descendants, the tree stays
     * at three levels and the parent holds no listings (listings live in leaf categories only).
     */
    private Category requireParent(Long parentId, Category self, int subtreeHeight) {
        Category parent = categoryRepository.findById(parentId)
                .orElseThrow(() -> new BusinessRuleException("Choose a parent category from the list."));
        for (Category p = parent; p != null; p = p.getParent()) {
            if (self != null && p.getId().equals(self.getId())) {
                throw new BusinessRuleException("A category cannot be moved inside itself.");
            }
        }
        if (depth(parent) + 1 + subtreeHeight > MAX_DEPTH) {
            throw new BusinessRuleException("The category tree has at most three levels. Choose a higher parent.");
        }
        boolean sameParent = self != null && self.getParent() != null && self.getParent().getId().equals(parentId);
        if (!sameParent && adminListings.countByCategoryId(parentId) > 0) {
            throw new BusinessRuleException("\"" + parent.getName()
                    + "\" has listings. Listings stay in the most specific category, so it cannot get subcategories.");
        }
        return parent;
    }

    private static int depth(Category c) {
        int d = 0;
        for (Category p = c.getParent(); p != null; p = p.getParent()) {
            d++;
        }
        return d;
    }

    /** Levels below the category (0 for a leaf). */
    private static int height(Category c) {
        int h = 0;
        for (Category child : c.getChildren()) {
            h = Math.max(h, 1 + height(child));
        }
        return h;
    }

    private void apply(Category c, CategoryForm form, Category parent) {
        String name = form.getName() == null ? "" : form.getName().trim();
        if (name.isEmpty()) {
            throw new BusinessRuleException("Enter a name.");
        }
        String slug;
        if (form.getSlug() == null || form.getSlug().isBlank()) {
            slug = uniqueSlug(slugify(name), c.getId());
        } else {
            slug = form.getSlug().trim();
            categoryRepository.findBySlug(slug).ifPresent(other -> {
                if (!other.getId().equals(c.getId())) {
                    throw new BusinessRuleException("The slug \"" + form.getSlug() + "\" is already used by \""
                            + other.getName() + "\".");
                }
            });
        }
        c.setName(name);
        c.setSlug(slug);
        c.setParent(parent);
        c.setSortOrder(form.getSortOrder() == null ? 0 : form.getSortOrder());
    }

    /** The slug, or the slug with -2, -3 ... when another category already uses it. */
    private String uniqueSlug(String base, Long selfId) {
        String candidate = base;
        for (int n = 2; n < 1000; n++) {
            var found = categoryRepository.findBySlug(candidate);
            if (found.isEmpty() || found.get().getId().equals(selfId)) {
                return candidate;
            }
            String suffix = "-" + n;
            candidate = (base.length() + suffix.length() > CategoryForm.SLUG_MAX
                    ? base.substring(0, CategoryForm.SLUG_MAX - suffix.length()) : base) + suffix;
        }
        throw new BusinessRuleException("Enter a slug by hand: the generated one is already taken.");
    }

    /** "Women's coats and jackets" becomes "womens-coats-and-jackets"; accents are dropped (š to s). */
    public static String slugify(String name) {
        String ascii = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replace("'", "")
                .replace("&", " and ");
        String slug = ascii.replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (slug.length() > CategoryForm.SLUG_MAX) {
            slug = slug.substring(0, CategoryForm.SLUG_MAX).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? "category" : slug;
    }
}
