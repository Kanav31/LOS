package com.lending.integration;

import com.lending.model.ApplicationStatus;
import com.lending.model.Customer;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import com.lending.service.BusinessException;
import com.lending.service.DisbursementConfirmation;
import com.lending.service.DisbursementService;
import com.lending.service.LoanApplicationService;
import com.lending.service.ReviewService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Disbursement integrity and transaction rollback against a real MySQL database. */
class DisbursementIntegrationTest {

    private final DisbursementService disbursementService = new DisbursementService();
    private final LoanApplicationService applicationService = new LoanApplicationService();

    @BeforeAll
    static void requireDatabase() {
        assumeTrue(DatabaseTestSupport.isDatabaseAvailable(), "MySQL not available");
    }

    @BeforeEach
    void cleanDatabase() throws Exception {
        DatabaseTestSupport.resetSchema();
    }

    @Test
    void shouldDisburseFullApprovedAmountOnce() throws Exception {
        String number = DatabaseTestSupport.createApprovedApplication("Disburse Customer");
        DisbursementConfirmation confirmation = disbursementService.disburse(number, null, "OPS01");

        assertEquals(number, confirmation.getApplicationNumber());
        assertEquals("Disburse Customer", confirmation.getCustomerName());
        assertEquals(0, new BigDecimal("100000").compareTo(confirmation.getDisbursement().getAmount()));
        assertEquals("DISB-20261026-0001", confirmation.getDisbursement().getReference());
        assertEquals(ApplicationStatus.DISBURSED, applicationService.getByNumber(number).getStatus());
        assertEquals("DISBURSED", lastHistoryAction(number));
    }

    @Test
    void shouldRejectRepeatedDisbursement() throws Exception {
        String number = DatabaseTestSupport.createApprovedApplication("Repeat Customer");
        disbursementService.disburse(number, "REF-A1", "OPS01");
        BusinessException error = assertThrows(BusinessException.class,
                () -> disbursementService.disburse(number, "REF-A2", "OPS01"));
        assertTrue(error.getMessage().contains("already been disbursed"));
        assertEquals(1, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM disbursements"));
    }

    @Test
    void shouldRejectDuplicateReferenceAcrossApplications() throws Exception {
        String first = DatabaseTestSupport.createApprovedApplication("First Customer");
        String second = DatabaseTestSupport.createApprovedApplication("Second Customer");
        disbursementService.disburse(first, "REF-SAME", "OPS01");
        BusinessException error = assertThrows(BusinessException.class,
                () -> disbursementService.disburse(second, "ref-same", "OPS01"));   // case-insensitive
        assertTrue(error.getMessage().contains("already used"));
        assertEquals(ApplicationStatus.APPROVED, applicationService.getByNumber(second).getStatus());
    }

    @Test
    void shouldEnforceUniqueConstraintsInDatabaseItself() throws Exception {
        String number = DatabaseTestSupport.createApprovedApplication("Constraint Customer");
        disbursementService.disburse(number, "REF-DB1", "OPS01");
        long applicationId = applicationService.getByNumber(number).getApplicationId();
        // Bypass the Java checks: the database must still refuse a second row for the same application
        assertThrows(java.sql.SQLException.class, () -> DatabaseTestSupport.runSql(
                "INSERT INTO disbursements (application_id, reference, amount, disbursed_at, disbursed_by) "
                        + "VALUES (" + applicationId + ", 'REF-DB2', 1, NOW(), 'X')"));
    }

    @Test
    void shouldRejectDisbursementFromDraftUnderReviewAndRejected() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Status Customer");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        String number = draft.getApplicationNumber();
        assertStatusBlocksDisbursement(number);                        // DRAFT

        applicationService.submit(number, "USR01");
        assertStatusBlocksDisbursement(number);                        // UNDER_REVIEW

        new ReviewService().reviewerReject(number, "REV01", "Not eligible");
        assertStatusBlocksDisbursement(number);                        // REJECTED
        assertEquals(0, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM disbursements"));
    }

    @Test
    void shouldRollBackEverythingWhenDisbursementFailsHalfWay() throws Exception {
        String number = DatabaseTestSupport.createApprovedApplication("Rollback Customer");
        int historyBefore = DatabaseTestSupport.countRows("SELECT COUNT(*) FROM application_history");

        assertThrows(IllegalStateException.class,
                () -> disbursementService.disburse(number, "REF-ROLLBACK", "OPS01", true));

        // The disbursement row was inserted inside the transaction, then rolled back
        assertEquals(0, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM disbursements"));
        assertEquals(ApplicationStatus.APPROVED, applicationService.getByNumber(number).getStatus());
        assertEquals(historyBefore, DatabaseTestSupport.countRows("SELECT COUNT(*) FROM application_history"));

        // And the same reference can be used for the real disbursement afterwards
        disbursementService.disburse(number, "REF-ROLLBACK", "OPS01");
        assertEquals(ApplicationStatus.DISBURSED, applicationService.getByNumber(number).getStatus());
    }

    @Test
    void shouldAllowNewApplicationAfterDisbursement() throws Exception {
        String number = DatabaseTestSupport.createApprovedApplication("Repeat Borrower");
        disbursementService.disburse(number, null, "OPS01");
        long customerId = applicationService.getByNumber(number).getCustomerId();
        LoanApplication next = DatabaseTestSupport.createDraft(customerId, LoanProduct.PERSONAL, "5000");
        assertEquals(ApplicationStatus.DRAFT, next.getStatus());
    }

    private void assertStatusBlocksDisbursement(String number) {
        BusinessException error = assertThrows(BusinessException.class,
                () -> disbursementService.disburse(number, null, "OPS01"));
        assertTrue(error.getMessage().contains("cannot disburse"), error.getMessage());
    }

    private String lastHistoryAction(String number) throws Exception {
        var history = applicationService.getHistory(number);
        return history.get(history.size() - 1).getAction();
    }
}
