package com.rehand.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.rehand.domain.Listing;
import com.rehand.dto.FavoriteState;
import com.rehand.dto.PageNav;
import com.rehand.service.AppUserDetails;
import com.rehand.service.FavoriteService;

/**
 * Favorite toggle (a plain form on the listing page and the favorites page; community.js sends the same
 * form with fetch() and gets JSON back) and the "Favorites" page.
 */
@Controller
public class FavoriteController {

    private final FavoriteService favoriteService;

    public FavoriteController(FavoriteService favoriteService) {
        this.favoriteService = favoriteService;
    }

    @PostMapping("/listings/{id:\\d+}/favorite")
    public String toggle(@PathVariable Long id,
                         @RequestParam(name = "from", required = false) String from,
                         @AuthenticationPrincipal AppUserDetails me,
                         RedirectAttributes redirect) {
        FavoriteState state = favoriteService.toggle(me.getId(), id);
        redirect.addFlashAttribute("flashSuccess", state.isFavorited()
                ? "Saved to your favorites." : "Removed from your favorites.");
        return "favorites".equals(from) ? "redirect:/favorites" : "redirect:/listings/" + id;
    }

    /** Same toggle for fetch(): answers {"favorited": true, "count": 3}. Errors fall back to the redirect above. */
    @PostMapping(path = "/listings/{id:\\d+}/favorite", headers = NavCountsAdvice.FETCH_HEADER + "=fetch",
            produces = "application/json")
    @ResponseBody
    public Map<String, Object> toggleJson(@PathVariable Long id, @AuthenticationPrincipal AppUserDetails me) {
        FavoriteState state = favoriteService.toggle(me.getId(), id);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("favorited", state.isFavorited());
        body.put("count", state.getCount());
        body.put("label", state.getCountLabel());
        return body;
    }

    @GetMapping("/favorites")
    public String list(@RequestParam(name = "page", defaultValue = "1") int page,
                       @AuthenticationPrincipal AppUserDetails me, Model model) {
        Page<Listing> listings = favoriteService.myFavorites(me.getId(), page - 1);
        model.addAttribute("listings", listings);
        model.addAttribute("pageWindow", PageNav.window(listings.getNumber() + 1, listings.getTotalPages()));
        model.addAttribute("pageBase", "/favorites?");
        model.addAttribute("tab", "favorites");
        return "favorites/list";
    }
}
