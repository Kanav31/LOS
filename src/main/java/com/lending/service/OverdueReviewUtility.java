package com.lending.service;

import com.lending.dao.AlertDao;
import com.lending.dao.LoanApplicationDao;
import com.lending.model.PendingReview;
import com.lending.model.UtilityRun;
import com.lending.util.AppConfig;
import com.lending.util.BusinessDateUtil;
import com.lending.util.CsvUtil;
import com.lending.util.CurrencyFormatter;
import com.lending.util.DatabaseUtil;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Daily utility that watches UNDER_REVIEW applications.
 *
 * Each run:
 *   1. finds every UNDER_REVIEW application
 *   2. counts calendar days since submission (using the business date)
 *   3. creates ONE persistent REVIEW_OVERDUE alert for applications waiting MORE than 2 days
 *      (already-alerted applications are skipped, so repeating the run is safe)
 *   4. exports ALL pending reviews to output/reports/pending_reviews_yyyyMMdd.csv
 *   5. records the run in utility_runs
 * It never changes an application's status.
 *
 * The scheduler and the "Run Utility Now" menu option both call run(), so the logic is shared.
 */
public class OverdueReviewUtility {

    public static final String UTILITY_NAME = "OVERDUE_REVIEW";
    public static final String ALERT_TYPE = "REVIEW_OVERDUE";

    private static final List<String> CSV_HEADER = List.of("ApplicationNumber", "CustomerName", "Product",
            "BranchCode", "RequestedAmount", "SubmittedDate", "DaysWaiting", "OverdueFlag");

    private final LoanApplicationDao applicationDao = new LoanApplicationDao();
    private final AlertDao alertDao = new AlertDao();
    private final UtilityRunRecorder recorder = new UtilityRunRecorder();

    /** Overdue means MORE than overdueDays calendar days: exactly 2 days is not overdue, 3 days is. */
    public static boolean isOverdue(LocalDate submittedDate, LocalDate businessDate, int overdueDays) {
        return BusinessDateUtil.calendarDaysBetween(submittedDate, businessDate) > overdueDays;
    }

    /**
     * synchronized: if the scheduler fires while a user is running it manually,
     * the second call waits for the first to finish instead of running in parallel.
     */
    public synchronized UtilityRun run(String triggeredBy) {
        UtilityRun run = recorder.start(UTILITY_NAME, triggeredBy);
        LocalDate businessDate = run.getBusinessDate();
        try {
            int overdueDays = AppConfig.getInt("utility.review.overdue.days");
            List<List<String>> csvRows = new ArrayList<>();
            int alertsCreated = 0;
            List<PendingReview> pendingReviews;

            try (Connection connection = DatabaseUtil.getConnection()) {
                pendingReviews = applicationDao.findPendingReviews(connection);
                LocalDateTime alertTime = BusinessDateUtil.now();
                for (PendingReview review : pendingReviews) {
                    boolean overdue = isOverdue(review.getSubmittedDate(), businessDate, overdueDays);
                    if (overdue && alertDao.insertIfAbsent(connection, review.getApplicationId(), ALERT_TYPE, alertTime)) {
                        alertsCreated++;
                    }
                    csvRows.add(toCsvRow(review, businessDate, overdue));
                }
            }

            Path csvFile = Paths.get(AppConfig.getString("output.reports.directory"),
                    "pending_reviews_" + businessDate.format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv");
            CsvUtil.write(csvFile, CSV_HEADER, csvRows);

            run.setApplicationsProcessed(pendingReviews.size());
            run.setAlertsCreated(alertsCreated);
            run.setOutputFile(csvFile.toString());
            run.setResult(UtilityRun.RESULT_SUCCESS);
        } catch (Exception e) {
            // Record the failure instead of letting it kill the scheduler thread.
            run.setResult(UtilityRun.RESULT_FAILED);
            run.setErrorMessage(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        recorder.complete(run);
        return run;
    }

    private List<String> toCsvRow(PendingReview review, LocalDate businessDate, boolean overdue) {
        long daysWaiting = BusinessDateUtil.calendarDaysBetween(review.getSubmittedDate(), businessDate);
        List<String> row = new ArrayList<>();
        row.add(review.getApplicationNumber());
        row.add(review.getCustomerName());
        row.add(review.getProduct().name());
        row.add(review.getBranchCode());
        // Indian format as required for all amounts; CsvUtil quotes it because it contains commas
        row.add(CurrencyFormatter.formatIndian(review.getRequestedAmount()));
        row.add(review.getSubmittedDate().toString());
        row.add(String.valueOf(daysWaiting));
        row.add(overdue ? "Yes" : "No");
        return row;
    }
}
