package io.github.n7onx.asterkoth.scheduler;

import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.Locale;

/**
 * A weekly or daily start time.
 *
 * @param day     day of the week, or null for every day
 * @param arenaId arena to start, or "random"
 */
public record ScheduleEntry(@Nullable DayOfWeek day, LocalTime time, String arenaId) {

    public static final String RANDOM = "random";
    public static final String DAILY = "DAILY";

    /** Parse "DAY:HH:mm:arena", where DAY may be DAILY. */
    public static ScheduleEntry parse(String input) {
        String[] parts = input.trim().split(":", 4);
        if (parts.length != 4 || parts[3].isBlank()) {
            throw new IllegalArgumentException("expected DAY:HH:mm:arena");
        }
        String dayName = parts[0].trim().toUpperCase(Locale.ROOT);
        DayOfWeek day = dayName.equals(DAILY) ? null : DayOfWeek.valueOf(dayName);
        LocalTime time = LocalTime.of(Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim()));
        return new ScheduleEntry(day, time, parts[3].trim().toLowerCase(Locale.ROOT));
    }

    public String serialize() {
        return dayName() + ":" + timeText() + ":" + arenaId;
    }

    public String dayName() {
        return day == null ? DAILY : day.name();
    }

    public String timeText() {
        return String.format("%02d:%02d", time.getHour(), time.getMinute());
    }

    public boolean isRandom() {
        return RANDOM.equals(arenaId);
    }

    /** The first start strictly after {@code now}, in the same timezone. */
    public ZonedDateTime next(ZonedDateTime now) {
        for (int days = 0;; days++) {
            ZonedDateTime candidate = now.toLocalDate().plusDays(days).atTime(time).atZone(now.getZone());
            if ((day == null || candidate.getDayOfWeek() == day) && candidate.isAfter(now)) {
                return candidate;
            }
        }
    }
}
