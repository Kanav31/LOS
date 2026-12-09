package com.lending.util;

import com.lending.model.ApplicationStatus;
import com.lending.service.OverdueReviewUtility;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Date rules, CSV escaping, scheduling arithmetic and the active-status rule. */
class SmallUtilitiesTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 10, 26);

    @Test
    void shouldNotBeOverdueAfterExactlyTwoCalendarDays() {
        assertFalse(OverdueReviewUtility.isOverdue(LocalDate.of(2026, 10, 24), BUSINESS_DATE, 2));
    }

    @Test
    void shouldBeOverdueAfterThreeCalendarDays() {
        // PDF example: submitted 23 Oct, checked 26 Oct -> 3 days -> overdue
        assertTrue(OverdueReviewUtility.isOverdue(LocalDate.of(2026, 10, 23), BUSINESS_DATE, 2));
    }

    @Test
    void shouldCountCompletedYearsForAge() {
        assertEquals(20, BusinessDateUtil.calculateAge(LocalDate.of(2005, 10, 27), BUSINESS_DATE));
        assertEquals(21, BusinessDateUtil.calculateAge(LocalDate.of(2005, 10, 26), BUSINESS_DATE));
    }

    @Test
    void shouldUseConfiguredBusinessDate() {
        // src/test/resources/application.properties sets business.date=2026-10-26
        assertEquals(BUSINESS_DATE, BusinessDateUtil.today());
        assertEquals(BUSINESS_DATE, BusinessDateUtil.now().toLocalDate());
    }

    @Test
    void shouldEscapeCsvValues() {
        assertEquals("Rahul Sharma", CsvUtil.escape("Rahul Sharma"));
        assertEquals("\"Sharma, Rahul\"", CsvUtil.escape("Sharma, Rahul"));
        assertEquals("\"Rahul \"\"RS\"\" Sharma\"", CsvUtil.escape("Rahul \"RS\" Sharma"));
        assertEquals("\"1,00,000.00\"", CsvUtil.escape("1,00,000.00"));
        assertEquals("", CsvUtil.escape(null));
    }

    @Test
    void shouldScheduleLaterTodayOrTomorrow() {
        LocalTime sixPm = LocalTime.of(18, 0);
        long hour = 3_600_000L;
        assertEquals(hour, UtilityScheduler.millisUntilNext(sixPm, LocalDateTime.of(2026, 10, 26, 17, 0)));
        assertEquals(23 * hour, UtilityScheduler.millisUntilNext(sixPm, LocalDateTime.of(2026, 10, 26, 19, 0)));
        assertEquals(24 * hour, UtilityScheduler.millisUntilNext(sixPm, LocalDateTime.of(2026, 10, 26, 18, 0)));
        // Fractions of a second are kept, so the job never starts early
        assertEquals(500, UtilityScheduler.millisUntilNext(sixPm, LocalDateTime.of(2026, 10, 26, 17, 59, 59, 500_000_000)));
    }

    @Test
    void shouldTreatOnlyInProgressStatusesAsActive() {
        assertTrue(ApplicationStatus.DRAFT.isActive());
        assertTrue(ApplicationStatus.UNDER_REVIEW.isActive());
        assertTrue(ApplicationStatus.CREDIT_APPROVAL.isActive());
        assertTrue(ApplicationStatus.APPROVED.isActive());
        assertFalse(ApplicationStatus.REJECTED.isActive());
        assertFalse(ApplicationStatus.DISBURSED.isActive());
        assertFalse(ApplicationStatus.CORE_BANKING_PUSH.isActive());
        assertFalse(ApplicationStatus.EXIT.isActive());
    }

    @Test
    void shouldHaveValidTestConfiguration() {
        assertTrue(AppConfig.validate().isEmpty(), "Config errors: " + AppConfig.validate());
    }
}
