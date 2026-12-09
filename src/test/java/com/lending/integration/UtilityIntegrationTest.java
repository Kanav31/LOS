package com.lending.integration;

import com.lending.model.ApplicationStatus;
import com.lending.model.Customer;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import com.lending.model.UtilityRun;
import com.lending.service.CoreDataPushUtility;
import com.lending.service.DisbursementService;
import com.lending.service.LoanApplicationService;
import com.lending.service.OverdueReviewUtility;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Overdue review utility and CoreDataPush utility, including repeat runs and failure recovery. */
class UtilityIntegrationTest {

    private final LoanApplicationService applicationService = new LoanApplicationService();
    private final DisbursementService disbursementService = new DisbursementService();

    @BeforeAll
    static void requireDatabase() {
        assumeTrue(DatabaseTestSupport.isDatabaseAvailable(), "MySQL not available");
    }

    @BeforeEach
    void cleanDatabase() throws Exception {
        DatabaseTestSupport.resetSchema();
    }

    // ---------- overdue review utility (business date 2026-10-26) ----------

    @Test
    void shouldAlertOnlyAfterMoreThanTwoDaysAndNeverDuplicate() throws Exception {
        String twoDays = submitPendingReview("Two Days", LocalDateTime.of(2026, 10, 24, 23, 59));
        String threeDays = submitPendingReview("Three Days", LocalDateTime.of(2026, 10, 23, 0, 1));
        OverdueReviewUtility utility = new OverdueReviewUtility();

        UtilityRun first = utility.run(UtilityRun.TRIGGER_MANUAL);
        assertEquals(UtilityRun.RESULT_SUCCESS, first.getResult(), first.getErrorMessage());
        assertEquals(2, first.getApplicationsProcessed());
        assertEquals(1, first.getAlertsCreated());

        UtilityRun second = utility.run(UtilityRun.TRIGGER_MANUAL);
        assertEquals(0, second.getAlertsCreated());
        assertEquals(1, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM system_alerts"));
        assertEquals(1, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM system_alerts a JOIN loan_applications la "
                + "ON la.application_id = a.application_id WHERE la.application_number = ?", threeDays));

        // Status is never changed by the utility
        assertEquals(ApplicationStatus.UNDER_REVIEW, applicationService.getByNumber(twoDays).getStatus());
        assertEquals(ApplicationStatus.UNDER_REVIEW, applicationService.getByNumber(threeDays).getStatus());
        assertEquals(2, DatabaseTestSupport.countRows(
                "SELECT COUNT(*) FROM utility_runs WHERE utility_name = 'OVERDUE_REVIEW' AND result = 'SUCCESS'"));
    }

    @Test
    void shouldExportAllPendingReviewsWithOverdueFlag() throws Exception {
        String twoDays = submitPendingReview("Two Days", LocalDateTime.of(2026, 10, 24, 10, 0));
        String threeDays = submitPendingReview("Sharma, \"RS\" Rahul", LocalDateTime.of(2026, 10, 23, 10, 0));

        UtilityRun run = new OverdueReviewUtility().run(UtilityRun.TRIGGER_MANUAL);
        Path csv = Path.of(run.getOutputFile());
        assertTrue(csv.endsWith("pending_reviews_20261026.csv"));

        List<String> lines = Files.readAllLines(csv);
        assertEquals("ApplicationNumber,CustomerName,Product,BranchCode,RequestedAmount,SubmittedDate,DaysWaiting,OverdueFlag",
                lines.get(0));
        assertEquals(3, lines.size());
        assertEquals(threeDays + ",\"Sharma, \"\"RS\"\" Rahul\",PERSONAL,BR001,\"1,00,000.00\",2026-10-23,3,Yes",
                lines.get(1));
        assertEquals(twoDays + ",Two Days,PERSONAL,BR001,\"1,00,000.00\",2026-10-24,2,No", lines.get(2));
    }

    // ---------- CoreDataPush ----------

    @Test
    void shouldPushEveryDisbursedApplicationOnceAndMoveToExit() throws Exception {
        String first = disbursedApplication("Core One");
        String second = disbursedApplication("Core Two");
        CoreDataPushUtility utility = new CoreDataPushUtility();

        UtilityRun run = utility.run(UtilityRun.TRIGGER_MANUAL);
        assertEquals(UtilityRun.RESULT_SUCCESS, run.getResult(), run.getErrorMessage());
        assertEquals(2, run.getApplicationsProcessed());
        assertEquals(ApplicationStatus.EXIT, applicationService.getByNumber(first).getStatus());
        assertEquals(ApplicationStatus.EXIT, applicationService.getByNumber(second).getStatus());
        assertEquals(2, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM NG_CORE_BANKING"));

        // Repeat runs: nothing new, no duplicates. Idle scheduled runs are not even logged.
        assertEquals(0, utility.run(UtilityRun.TRIGGER_MANUAL).getApplicationsProcessed());
        assertNull(utility.run(UtilityRun.TRIGGER_SCHEDULER));
        assertEquals(2, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM NG_CORE_BANKING"));

        List<String> actions = historyActions(first);
        assertEquals("CORE_BANKING_PUSH_STARTED", actions.get(actions.size() - 2));
        assertEquals("CORE_BANKING_PUSH_COMPLETED", actions.get(actions.size() - 1));
    }

    @Test
    void shouldCopyCustomerAndLoanDetailsIntoCoreBanking() throws Exception {
        String number = disbursedApplication("Core Details");
        new CoreDataPushUtility().run(UtilityRun.TRIGGER_MANUAL);
        assertEquals(1, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM NG_CORE_BANKING cb "
                + "JOIN loan_applications la ON la.application_id = cb.ApplicationID "
                + "WHERE la.application_number = ? AND cb.CustomerName = 'Core Details' AND cb.DOB = '1996-01-01' "
                + "AND cb.ApprovedAmount = 100000 AND cb.DisbursedAmount = 100000 AND cb.DisbursedDate = '2026-10-26' "
                + "AND cb.Address = '1 Test Street, Test City' AND cb.KYCDetails LIKE 'PAN: TEST%'", number));
    }

    @Test
    void shouldLeaveFailedPushRecoverableAndRetryLater() throws Exception {
        String good = disbursedApplication("Core Good");
        String bad = disbursedApplication("Core Bad");
        long badId = applicationService.getByNumber(bad).getApplicationId();
        long badCustomer = applicationService.getByNumber(bad).getCustomerId();
        // Simulate a conflicting row already in core banking (wrong amount) for the "bad" application
        DatabaseTestSupport.runSql("INSERT INTO NG_CORE_BANKING (CustomerID, ApplicationID, CustomerName, Address, DOB, "
                + "KYCDetails, ApprovedAmount, DisbursedAmount, DisbursedDate, PushedAt) VALUES (" + badCustomer + ", "
                + badId + ", 'X', 'X', '1990-01-01', 'X', 1, 1, '2026-10-26', NOW())");

        UtilityRun run = new CoreDataPushUtility().run(UtilityRun.TRIGGER_MANUAL);
        assertEquals(UtilityRun.RESULT_PARTIAL, run.getResult());
        assertEquals(1, run.getApplicationsProcessed());
        assertTrue(run.getErrorMessage().contains("DIFFERENT record"));
        assertEquals(ApplicationStatus.EXIT, applicationService.getByNumber(good).getStatus());
        // Rolled back: still DISBURSED (not stuck in CORE_BANKING_PUSH), no extra history
        assertEquals(ApplicationStatus.DISBURSED, applicationService.getByNumber(bad).getStatus());
        assertEquals("DISBURSED", historyActions(bad).get(historyActions(bad).size() - 1));

        // After the bad row is fixed, a NEW utility instance (= after an application restart) picks it up
        DatabaseTestSupport.runSql("DELETE FROM NG_CORE_BANKING WHERE ApplicationID = " + badId);
        UtilityRun retry = new CoreDataPushUtility().run(UtilityRun.TRIGGER_SCHEDULER);
        assertEquals(UtilityRun.RESULT_SUCCESS, retry.getResult());
        assertEquals(ApplicationStatus.EXIT, applicationService.getByNumber(bad).getStatus());
        assertEquals(2, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM NG_CORE_BANKING"));
    }

    @Test
    void shouldAcceptMatchingExistingCoreRecordWithoutDuplicating() throws Exception {
        String number = disbursedApplication("Core Existing");
        LoanApplication application = applicationService.getByNumber(number);
        DatabaseTestSupport.runSql("INSERT INTO NG_CORE_BANKING (CustomerID, ApplicationID, CustomerName, Address, DOB, "
                + "KYCDetails, ApprovedAmount, DisbursedAmount, DisbursedDate, PushedAt) VALUES ("
                + application.getCustomerId() + ", " + application.getApplicationId()
                + ", 'Core Existing', 'A', '1996-01-01', 'K', 100000, 100000, '2026-10-26', NOW())");

        new CoreDataPushUtility().run(UtilityRun.TRIGGER_MANUAL);
        assertEquals(ApplicationStatus.EXIT, applicationService.getByNumber(number).getStatus());
        assertEquals(1, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM NG_CORE_BANKING"));
    }

    // ---------- helpers ----------

    private String submitPendingReview(String customerName, LocalDateTime submittedAt) throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer(customerName);
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        applicationService.submit(draft.getApplicationNumber(), "USR01");
        DatabaseTestSupport.setSubmittedAt(draft.getApplicationNumber(), submittedAt);
        return draft.getApplicationNumber();
    }

    private String disbursedApplication(String customerName) throws Exception {
        String number = DatabaseTestSupport.createApprovedApplication(customerName);
        disbursementService.disburse(number, null, "OPS01");
        return number;
    }

    private List<String> historyActions(String number) throws Exception {
        return applicationService.getHistory(number).stream().map(h -> h.getAction()).toList();
    }
}
