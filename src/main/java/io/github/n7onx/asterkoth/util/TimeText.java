package io.github.n7onx.asterkoth.util;

/** Formats durations for display. */
public final class TimeText {

    private TimeText() {
    }

    /** 75 becomes "1:15", 3700 becomes "1:01:40". */
    public static String clock(long seconds) {
        long total = Math.max(0, seconds);
        long h = total / 3600;
        long m = total % 3600 / 60;
        long s = total % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    /** 90061 becomes "1d 1h 1m", 45 becomes "45s". */
    public static String countdown(long seconds) {
        long total = Math.max(0, seconds);
        if (total < 60) {
            return total + "s";
        }
        long d = total / 86400;
        long h = total % 86400 / 3600;
        long m = total % 3600 / 60;
        StringBuilder text = new StringBuilder();
        if (d > 0) text.append(d).append("d ");
        if (h > 0) text.append(h).append("h ");
        if (m > 0) text.append(m).append("m ");
        return text.toString().trim();
    }
}
