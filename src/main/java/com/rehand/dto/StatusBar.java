package com.rehand.dto;

/**
 * One bar of a pure HTML and CSS bar chart. The width is a CSS class ({@code bar--w0} to {@code bar--w100}
 * in steps of 5), because the Content Security Policy forbids style attributes.
 */
public class StatusBar {

    private final String key;
    private final long count;
    private final int percent;

    public StatusBar(String key, long count, long max) {
        this.key = key;
        this.count = count;
        this.percent = max <= 0 ? 0 : (int) Math.round(count * 100.0 / max);
    }

    /** The enum constant name, used for the label (messages.properties) and the colour class. */
    public String getKey() {
        return key;
    }

    public long getCount() {
        return count;
    }

    public int getPercent() {
        return percent;
    }

    /** Width class rounded to the nearest 5 percent; a non-zero count is never drawn narrower than 5. */
    public String getWidthClass() {
        int step = (int) Math.round(percent / 5.0) * 5;
        if (count > 0 && step == 0) {
            step = 5;
        }
        return "bar--w" + Math.max(0, Math.min(100, step));
    }
}
