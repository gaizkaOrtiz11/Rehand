package com.rehand.web.admin;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.Category;
import com.rehand.dto.AdminCategoryRow;
import com.rehand.dto.CategoryForm;
import com.rehand.exception.BusinessRuleException;
import com.rehand.exception.NotFoundException;
import com.rehand.service.AdminService;
import com.rehand.service.AppUserDetails;

/**
 * Category tree management: tree table with the "new category" form, an edit page per category and
 * delete. Validation errors re-render the page with the typed values; everything else uses PRG.
 */
@Controller
public class AdminCategoryController {

    private final AdminService adminService;

    public AdminCategoryController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/admin/categories")
    public String tree(@AuthenticationPrincipal AppUserDetails me, Model model) {
        if (!model.containsAttribute("categoryForm")) {
            model.addAttribute("categoryForm", new CategoryForm());
        }
        return treePage(me, model);
    }

    @PostMapping("/admin/categories")
    public String create(@Valid @ModelAttribute("categoryForm") CategoryForm form, BindingResult binding,
                         @AuthenticationPrincipal AppUserDetails me, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                Category c = adminService.createCategory(me.getId(), form);
                redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS,
                        "Category \"" + c.getName() + "\" was created with the address /categories/" + c.getSlug() + ".");
                return "redirect:/admin/categories";
            } catch (BusinessRuleException e) {
                binding.reject("category.rule", e.getMessage());
            }
        }
        return treePage(me, model);
    }

    @GetMapping("/admin/categories/{id:\\d+}")
    public String edit(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, Model model) {
        if (!model.containsAttribute("categoryForm")) {
            model.addAttribute("categoryForm", adminService.categoryForm(me.getId(), id));
        }
        return editPage(id, me, model);
    }

    @PostMapping("/admin/categories/{id:\\d+}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("categoryForm") CategoryForm form,
                         BindingResult binding, @AuthenticationPrincipal AppUserDetails me,
                         Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                Category c = adminService.updateCategory(me.getId(), id, form);
                redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, "Category \"" + c.getName() + "\" was saved.");
                return "redirect:/admin/categories";
            } catch (BusinessRuleException e) {
                binding.reject("category.rule", e.getMessage());
            }
        }
        return editPage(id, me, model);
    }

    @PostMapping("/admin/categories/{id:\\d+}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        try {
            String name = adminService.deleteCategory(me.getId(), id);
            redirect.addFlashAttribute(AdminSupport.FLASH_SUCCESS, "Category \"" + name + "\" was deleted.");
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute(AdminSupport.FLASH_ERROR, e.getMessage());
        }
        return "redirect:/admin/categories";
    }

    private String treePage(AppUserDetails me, Model model) {
        List<AdminCategoryRow> rows = adminService.categoryRows(me.getId());
        model.addAttribute("rows", rows);
        model.addAttribute("parentOptions", parentOptions(rows, null));
        return "admin/categories";
    }

    private String editPage(Long id, AppUserDetails me, Model model) {
        List<AdminCategoryRow> rows = adminService.categoryRows(me.getId());
        AdminCategoryRow current = null;
        for (AdminCategoryRow r : rows) {
            if (r.getId().equals(id)) {
                current = r;
            }
        }
        if (current == null) {
            throw new NotFoundException("Category not found: " + id);
        }
        model.addAttribute("category", current);
        model.addAttribute("parentOptions", parentOptions(rows, id));
        return "admin/category-edit";
    }

    /**
     * Categories that can be a parent: levels 1 and 2 only, and on the edit page not the category itself or
     * anything below it (the rows are in tree order, so the subtree is the run of deeper rows after it).
     */
    static List<AdminCategoryRow> parentOptions(List<AdminCategoryRow> rows, Long excludeId) {
        List<AdminCategoryRow> out = new ArrayList<>();
        int skipDeeperThan = -1;
        for (AdminCategoryRow r : rows) {
            if (skipDeeperThan >= 0) {
                if (r.getDepth() > skipDeeperThan) {
                    continue;
                }
                skipDeeperThan = -1;
            }
            if (excludeId != null && r.getId().equals(excludeId)) {
                skipDeeperThan = r.getDepth();
                continue;
            }
            if (r.isCanHaveChildren()) {
                out.add(r);
            }
        }
        return out;
    }
}
