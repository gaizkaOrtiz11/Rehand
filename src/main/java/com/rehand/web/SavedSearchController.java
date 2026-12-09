package com.rehand.web;

import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.SavedSearch;
import com.rehand.dto.ListingSearchCriteria;
import com.rehand.exception.BusinessRuleException;
import com.rehand.service.AppUserDetails;
import com.rehand.service.SavedSearchService;

/**
 * Saved searches: "Save this search" on the browse page posts the current filters (same parameter
 * names as GET /listings) with a name; the list page runs, switches alerts and deletes them.
 */
@Controller
public class SavedSearchController {

    private final SavedSearchService savedSearchService;

    public SavedSearchController(SavedSearchService savedSearchService) {
        this.savedSearchService = savedSearchService;
    }

    @PostMapping("/saved-searches")
    public String create(@ModelAttribute("criteria") ListingSearchCriteria criteria,
                         BindingResult ignoredBindingErrors,
                         @RequestParam(name = "name", required = false) String name,
                         @RequestParam(name = "notify", defaultValue = "false") boolean notify,
                         @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        criteria.setPage(1);
        String back = "redirect:" + ListingSearchCriteria.listingsUrl(criteria.queryString(null, null));
        try {
            SavedSearch saved = savedSearchService.create(me.getId(), name, criteria, notify);
            List<String> unsaved = SavedSearchService.unsavedFilters(criteria);
            String text = "Search \"" + saved.getName() + "\" saved."
                    + (notify ? " We will tell you about new matches." : "");
            if (!unsaved.isEmpty()) {
                text += " Not kept: " + String.join(", ", unsaved) + ".";
            }
            redirect.addFlashAttribute("flashSuccess", text);
        } catch (BusinessRuleException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return back;
    }

    @GetMapping("/saved-searches")
    public String list(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("searches", savedSearchService.list(me.getId()));
        model.addAttribute("maxSearches", SavedSearch.MAX_PER_USER);
        model.addAttribute("tab", "searches");
        return "saved-searches/list";
    }

    @PostMapping("/saved-searches/{id:\\d+}/notify")
    public String notify(@PathVariable Long id,
                         @RequestParam(name = "notify", defaultValue = "false") boolean notify,
                         @AuthenticationPrincipal AppUserDetails me, RedirectAttributes redirect) {
        SavedSearch s = savedSearchService.setNotify(me.getId(), id, notify);
        redirect.addFlashAttribute("flashSuccess", notify
                ? "Alerts are on for \"" + s.getName() + "\"."
                : "Alerts are off for \"" + s.getName() + "\".");
        return "redirect:/saved-searches";
    }

    @PostMapping("/saved-searches/{id:\\d+}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        String name = savedSearchService.delete(me.getId(), id);
        redirect.addFlashAttribute("flashSuccess", "Saved search \"" + name + "\" deleted.");
        return "redirect:/saved-searches";
    }
}
