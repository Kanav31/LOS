package com.lending.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.time.temporal.ChronoUnit;

/**
 * The single place that decides "what is today" for business purposes.
 *
 * If business.date is configured, the whole application behaves as if it is that
 * date. Business timestamps combine that date with the real current time.
 * All services use this class so dates never disagree between features.
 */
public final class BusinessDateUtil {

    private BusinessDateUtil() {
    }

    /** The configured business date, or today's real date if none is configured. */
    public static LocalDate today() {
        String configured = AppConfig.getOptionalString("business.date");
        if (configured.isEmpty()) {
            return LocalDate.now();
        }
        return LocalDate.parse(configured);
    }

    /** Business date + real current time (seconds precision), used for all business timestamps. */
    public static LocalDateTime now() {
        return LocalDateTime.of(today(), LocalTime.now().withNano(0));
    }

    /** Completed years between date of birth and the given date (e.g. 20 until the 21st birthday). */
    public static int calculateAge(LocalDate dateOfBirth, LocalDate onDate) {
        return Period.between(dateOfBirth, onDate).getYears();
    }

    /**
     * Calendar days between two dates, ignoring the time of day.
     * Submitted on 23 Oct, checked on 26 Oct = 3 days (not "72 hours").
     */
    public static long calendarDaysBetween(LocalDate from, LocalDate to) {
        return ChronoUnit.DAYS.between(from, to);
    }
}
