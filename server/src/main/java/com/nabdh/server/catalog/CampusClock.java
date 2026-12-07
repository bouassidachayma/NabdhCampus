package com.nabdh.server.catalog;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

/**
 * Time source of the server. With {@code -Dnabdh.demoTime=MONDAY_09:30} (or "MONDAY 09:30") the clock keeps ticking
 * but starts at that moment, so the timetable-based features can be demonstrated on any day.
 */
public final class CampusClock {

    private CampusClock() { }

    public static Clock create() {
        Clock system = Clock.systemDefaultZone();
        String demo = System.getProperty("nabdh.demoTime");
        if (demo == null || demo.trim().isEmpty()) {
            return system;
        }
        try {
            String[] parts = demo.trim().replace('_', ' ').split("\\s+");
            DayOfWeek day = DayOfWeek.valueOf(parts[0].toUpperCase(Locale.ROOT));
            LocalTime time = LocalTime.parse(parts[1]);
            LocalDateTime now = LocalDateTime.now(system);
            LocalDate date = now.toLocalDate().with(TemporalAdjusters.nextOrSame(day));
            return Clock.offset(system, Duration.between(now, LocalDateTime.of(date, time)));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(
                    "Invalid nabdh.demoTime '" + demo + "', expected e.g. \"MONDAY 09:30\"", e);
        }
    }
}
