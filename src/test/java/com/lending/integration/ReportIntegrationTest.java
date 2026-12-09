package com.lending.integration;

import com.lending.model.ApplicationStatus;
import com.lending.model.LoanProduct;
import com.lending.model.ReportTable;
import com.lending.service.BusinessException;
import com.lending.service.ReportService;
import com.lending.service.ReportService.DisbursementGrouping;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * The six reports, checked against the known seed data (sql/seed.sql) with business date 2026-10-26.
 * The seed data is loaded once; these tests only read.
 */
class ReportIntegrationTest {

    private static final LocalDate SEP_1 = LocalDate.of(2026, 9, 1);
    private static final LocalDate OCT_31 = LocalDate.of(2026, 10, 31);

    private final ReportService reportService = new ReportService();

    @BeforeAll
    static void loadSeedData() throws Exception {
        assumeTrue(DatabaseTestSupport.isDatabaseAvailable(), "MySQL not available");
        DatabaseTestSupport.resetSchema();
        DatabaseTestSupport.runSqlFile(Paths.get("sql", "seed.sql"));
    }

    @Test
    void reportOneShouldFilterByProductAndStatus() throws Exception {
        assertEquals(10, reportService.applicationRegister(null, null).getRows().size());
        assertEquals(7, reportService.applicationRegister(LoanProduct.PERSONAL, null).getRows().size());
        assertEquals(2, reportService.applicationRegister(null, ApplicationStatus.UNDER_REVIEW).getRows().size());
        ReportTable both = reportService.applicationRegister(LoanProduct.PERSONAL, ApplicationStatus.UNDER_REVIEW);
        assertEquals(1, both.getRows().size());
        assertEquals("LOAN-20261024-0001", both.getRows().get(0).get(0));
        assertEquals(List.of("Application No", "Customer", "Product", "Requested Amount", "EMI", "Status",
                "Submitted On"), both.getColumns());
    }

    @Test
    void reportTwoShouldGroupByProductStatusAndByBranchProduct() throws Exception {
        ReportTable byStatus = reportService.pipelineByProductAndStatus();
        List<Object> personalExit = findRow(byStatus, "PERSONAL", "EXIT");
        assertEquals(2L, ((Number) personalExit.get(2)).longValue());
        assertAmount("450000", personalExit.get(3));

        ReportTable byBranch = reportService.pipelineByBranchAndProduct();
        List<Object> br001Personal = findRow(byBranch, "BR001", "PERSONAL");   // apps 1, 6, 9
        assertEquals(3L, ((Number) br001Personal.get(3)).longValue());
        assertAmount("380000", br001Personal.get(4));
    }

    @Test
    void reportThreeShouldGroupDailyMonthlyQuarterlyAndByBranch() throws Exception {
        assertEquals(3, reportService.disbursements(SEP_1, OCT_31, DisbursementGrouping.DAILY).getRows().size());

        ReportTable monthly = reportService.disbursements(SEP_1, OCT_31, DisbursementGrouping.MONTHLY);
        assertEquals(2, monthly.getRows().size());
        assertEquals("2026-10", monthly.getRows().get(1).get(0));
        assertAmount("800000", monthly.getRows().get(1).get(2));

        ReportTable quarterly = reportService.disbursements(SEP_1, OCT_31, DisbursementGrouping.QUARTERLY);
        assertEquals("2026-Q3", quarterly.getRows().get(0).get(0));
        assertEquals("2026-Q4", quarterly.getRows().get(1).get(0));

        assertEquals(3, reportService.disbursements(SEP_1, OCT_31, DisbursementGrouping.BRANCH).getRows().size());
    }

    @Test
    void reportThreeShouldIncludeWholeEndDate() throws Exception {
        // A disbursement at 10:00 on 18 Oct must be counted when the range ends on 18 Oct
        LocalDate oct18 = LocalDate.of(2026, 10, 18);
        assertEquals(1, reportService.disbursements(oct18, oct18, DisbursementGrouping.DAILY).getRows().size());
        assertThrows(BusinessException.class,
                () -> reportService.disbursements(OCT_31, SEP_1, DisbursementGrouping.DAILY));
    }

    @Test
    void reportFourShouldListOnlyReviewsOlderThanTwoDays() throws Exception {
        ReportTable overdue = reportService.overdueReviews();
        assertEquals(1, overdue.getRows().size());              // 23 Oct (3 days); 24 Oct (2 days) excluded
        assertEquals("LOAN-20261023-0001", overdue.getRows().get(0).get(0));
        assertEquals(3L, ((Number) overdue.getRows().get(0).get(5)).longValue());
    }

    @Test
    void reportFiveShouldListEachCustomerWithoutDisbursementOnce() throws Exception {
        ReportTable report = reportService.customersWithoutDisbursement();
        // Priya, Amit (2 applications, none disbursed), Sneha (2), Ananya. Kavya has no application.
        assertEquals(4, report.getRows().size());
        assertEquals(List.of(2L, 3L, 4L, 6L), firstColumnAsLongs(report));
    }

    @Test
    void reportSixShouldListRepeatApplicantsWithTotals() throws Exception {
        ReportTable report = reportService.repeatApplicants();
        assertEquals(3, report.getRows().size());
        assertEquals(List.of(1L, 3L, 4L), firstColumnAsLongs(report));
        assertAmount("700000", report.getRows().get(0).get(3));   // Rahul: 2,00,000 + 5,00,000
    }

    private static List<Object> findRow(ReportTable table, String first, String second) {
        for (List<Object> row : table.getRows()) {
            if (first.equals(row.get(0)) && (second.equals(row.get(1)) || second.equals(row.get(2)))) {
                return row;
            }
        }
        throw new AssertionError("Row not found: " + first + "/" + second);
    }

    private static List<Long> firstColumnAsLongs(ReportTable table) {
        return table.getRows().stream().map(row -> ((Number) row.get(0)).longValue()).toList();
    }

    private static void assertAmount(String expected, Object actual) {
        assertEquals(0, new BigDecimal(expected).compareTo((BigDecimal) actual), "Amount was " + actual);
    }
}
