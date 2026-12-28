package io.github.n7onx.asterkoth.scheduler;

import org.junit.jupiter.api.Test;

import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScheduleEntryTest {

    private static void assertNext(String entry, String now, String expected) {
        assertEquals(ZonedDateTime.parse(expected), ScheduleEntry.parse(entry).next(ZonedDateTime.parse(now)));
    }

    @Test
    void weekly() {
        // 1 January 2026 is a Thursday.
        assertNext("THURSDAY:18:00:a", "2026-01-01T12:00Z[UTC]", "2026-01-01T18:00Z[UTC]");
        assertNext("THURSDAY:18:00:a", "2026-01-01T18:00Z[UTC]", "2026-01-08T18:00Z[UTC]");
        assertNext("MONDAY:18:00:a", "2026-01-01T12:00Z[UTC]", "2026-01-05T18:00Z[UTC]");
    }

    @Test
    void daily() {
        assertNext("DAILY:18:00:a", "2026-01-01T17:59:59Z[UTC]", "2026-01-01T18:00Z[UTC]");
        assertNext("daily:18:00:a", "2026-01-01T18:00:01Z[UTC]", "2026-01-02T18:00Z[UTC]");
    }

    @Test
    void keepsLocalTimeWhenClocksChange() {
        assertNext("DAILY:18:00:a", "2026-03-28T19:00+01:00[Europe/Paris]", "2026-03-29T18:00+02:00[Europe/Paris]");
    }

    @Test
    void roundTripsAndRejectsMistakes() {
        assertEquals("SATURDAY:08:05:my_koth", ScheduleEntry.parse("saturday:8:05:My_Koth").serialize());
        for (String bad : new String[] { "", "SATURDAY", "SATURDAY:18:00", "SATURDAY:18:00:", "FUNDAY:18:00:a",
                "SATURDAY:25:00:a", "SATURDAY:aa:00:a" }) {
            assertThrows(RuntimeException.class, () -> ScheduleEntry.parse(bad), bad);
        }
    }
}
