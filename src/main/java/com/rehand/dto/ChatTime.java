package com.rehand.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Short date and time labels of the chat pages: "14:05", "Yesterday", "3 Dec", "3 Dec 2025". */
public final class ChatTime {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE d MMM", Locale.ENGLISH);

    private ChatTime() {
    }

    /** Inbox column: the time for today, "Yesterday", the day this year, otherwise day and year. */
    public static String when(LocalDateTime at, LocalDate today) {
        if (at == null || today == null) {
            return "";
        }
        LocalDate day = at.toLocalDate();
        if (day.equals(today)) {
            return TIME.format(at);
        }
        if (day.equals(today.minusDays(1))) {
            return "Yesterday";
        }
        return day.getYear() == today.getYear() ? DAY.format(day) : DAY_YEAR.format(day);
    }

    /** Date divider in a thread: "Today", "Yesterday", the weekday in the last week, otherwise the date. */
    public static String dayLabel(LocalDate day, LocalDate today) {
        if (day == null || today == null) {
            return "";
        }
        if (day.equals(today)) {
            return "Today";
        }
        if (day.equals(today.minusDays(1))) {
            return "Yesterday";
        }
        if (day.isAfter(today.minusDays(7)) && day.isBefore(today)) {
            return WEEKDAY.format(day);
        }
        return day.getYear() == today.getYear() ? DAY.format(day) : DAY_YEAR.format(day);
    }

    /** "14:05". */
    public static String time(LocalDateTime at) {
        return at == null ? "" : TIME.format(at);
    }

    /**
     * One-line preview of a message body: line breaks become spaces, runs of white space shrink to one,
     * and text longer than {@code max} characters is cut at a word boundary with "...".
     */
    public static String snippet(String body, int max) {
        if (body == null) {
            return "";
        }
        String flat = body.replaceAll("\\s+", " ").strip();
        if (flat.length() <= max) {
            return flat;
        }
        String cut = flat.substring(0, max);
        int space = cut.lastIndexOf(' ');
        if (space > max / 2) {
            cut = cut.substring(0, space);
        }
        return cut.stripTrailing() + "...";
    }
}
