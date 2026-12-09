package com.rehand.web.admin;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import com.rehand.dto.ReturnTo;

/** Small helpers shared by the admin controllers. */
final class AdminSupport {

    static final String FLASH_SUCCESS = "flashSuccess";
    static final String FLASH_ERROR = "flashError";

    private AdminSupport() {
    }

    /** The enum constant for a filter value, or null for blank or unknown values ("all"). */
    static <E extends Enum<E>> E parse(Class<E> type, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Redirect target after an admin action: the list the form came from (hidden field "back") when it is a
     * safe local path inside /admin, otherwise the fallback. Keeps search, filters and page after the action.
     */
    static String back(String back, String fallback) {
        String safe = ReturnTo.sanitize(back);
        return "redirect:" + (safe != null && safe.startsWith("/admin") ? safe : fallback);
    }

    /** Query-string piece "name=value&" for the pagination links, or "" when the value is empty. */
    static String param(String name, String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return name + "=" + URLEncoder.encode(value.trim(), StandardCharsets.UTF_8) + "&";
    }
}
