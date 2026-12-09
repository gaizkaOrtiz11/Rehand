package com.rehand.web.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.rehand.domain.Role;
import com.rehand.dto.AdminCategoryRow;

/** Redirect targets, filter parsing and the parent options of the category forms. */
class AdminSupportTest {

    @Test
    void backOnlyAcceptsLocalAdminPaths() {
        assertThat(AdminSupport.back("/admin/users?q=mikel&page=2", "/admin/users")).isEqualTo("redirect:/admin/users?q=mikel&page=2");
        assertThat(AdminSupport.back("https://evil.example/admin", "/admin/users")).isEqualTo("redirect:/admin/users");
        assertThat(AdminSupport.back("//evil.example", "/admin/users")).isEqualTo("redirect:/admin/users");
        assertThat(AdminSupport.back("/orders", "/admin/users")).isEqualTo("redirect:/admin/users");
        assertThat(AdminSupport.back(null, "/admin/listings")).isEqualTo("redirect:/admin/listings");
    }

    @Test
    void parseIgnoresUnknownValues() {
        assertThat(AdminSupport.parse(Role.class, "admin")).isEqualTo(Role.ADMIN);
        assertThat(AdminSupport.parse(Role.class, "root")).isNull();
        assertThat(AdminSupport.parse(Role.class, "")).isNull();
    }

    @Test
    void paramEncodesTheValue() {
        assertThat(AdminSupport.param("q", "a b&c")).isEqualTo("q=a+b%26c&");
        assertThat(AdminSupport.param("q", " ")).isEqualTo("");
    }

    @Test
    void parentOptionsSkipTheCategoryItsSubtreeAndThirdLevel() {
        List<AdminCategoryRow> rows = List.of(
                new AdminCategoryRow(1L, "Clothing", "clothing", 1, 0, null, 0, 1),
                new AdminCategoryRow(13L, "Shoes", "shoes", 1, 1, 1L, 0, 1),
                new AdminCategoryRow(130L, "Boots", "boots", 1, 2, 13L, 0, 0),
                new AdminCategoryRow(4L, "Books", "books", 2, 0, null, 0, 0));
        assertThat(AdminCategoryController.parentOptions(rows, null)).hasSize(3);
        List<AdminCategoryRow> forClothing = AdminCategoryController.parentOptions(rows, 1L);
        assertThat(forClothing).hasSize(1);
        assertThat(forClothing.get(0).getName()).isEqualTo("Books");
    }
}
