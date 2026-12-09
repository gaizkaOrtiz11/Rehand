package com.rehand.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import com.rehand.domain.Order;
import com.rehand.domain.Report;
import com.rehand.domain.User;

/** Everything the admin dashboard shows, read in one transaction by AdminService. */
public class DashboardView {

    private final String period;
    private final long users;
    private final long bannedUsers;
    private final long activeListings;
    private final long openReports;
    private final long orders;
    private final BigDecimal revenue;
    private final long completed;
    private final List<StatusBar> orderBars;
    private final List<Order> recentOrders;
    private final List<User> recentUsers;
    private final List<Report> recentReports;

    public DashboardView(String period, long users, long bannedUsers, long activeListings, long openReports,
                         long orders, BigDecimal revenue, long completed, List<StatusBar> orderBars, List<Order> recentOrders,
                         List<User> recentUsers, List<Report> recentReports) {
        this.period = period;
        this.users = users;
        this.bannedUsers = bannedUsers;
        this.activeListings = activeListings;
        this.openReports = openReports;
        this.orders = orders;
        this.revenue = revenue;
        this.completed = completed;
        this.orderBars = orderBars;
        this.recentOrders = recentOrders;
        this.recentUsers = recentUsers;
        this.recentReports = recentReports;
    }

    /** The chosen period key: 7d, 30d, 365d or all. */
    public String getPeriod() {
        return period;
    }

    public long getUsers() {
        return users;
    }

    public long getBannedUsers() {
        return bannedUsers;
    }

    public long getActiveListings() {
        return activeListings;
    }

    public long getOpenReports() {
        return openReports;
    }

    /** Orders placed in the period. */
    public long getOrders() {
        return orders;
    }

    /** Sum of the prices of the orders completed in the period. */
    public BigDecimal getRevenue() {
        return revenue;
    }

    /** Orders completed in the period (the ones summed in {@link #getRevenue()}). */
    public long getCompleted() {
        return completed;
    }

    /** Average price of the orders completed in the period, or null when there is none. */
    public BigDecimal getAverageCompleted() {
        return completed == 0 ? null : revenue.divide(BigDecimal.valueOf(completed), 2, RoundingMode.HALF_UP);
    }

    public List<StatusBar> getOrderBars() {
        return orderBars;
    }

    public List<Order> getRecentOrders() {
        return recentOrders;
    }

    public List<User> getRecentUsers() {
        return recentUsers;
    }

    public List<Report> getRecentReports() {
        return recentReports;
    }
}
