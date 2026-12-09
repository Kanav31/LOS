package com.lending.integration;

import com.lending.model.ApplicationHistory;
import com.lending.model.ApplicationStatus;
import com.lending.model.Customer;
import com.lending.model.EligibilityResult;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import com.lending.service.BusinessException;
import com.lending.service.CustomerService;
import com.lending.service.LoanApplicationService;
import com.lending.service.ReviewService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Customer, application, submission, review and credit approval against a real MySQL database. */
class LoanWorkflowIntegrationTest {

    private final CustomerService customerService = new CustomerService();
    private final LoanApplicationService applicationService = new LoanApplicationService();
    private final ReviewService reviewService = new ReviewService();

    @BeforeAll
    static void requireDatabase() {
        assumeTrue(DatabaseTestSupport.isDatabaseAvailable(), "MySQL not available");
    }

    @BeforeEach
    void cleanDatabase() throws Exception {
        DatabaseTestSupport.resetSchema();
    }

    // ---------- customers ----------

    @Test
    void shouldCreateCustomerAndFindItAgain() throws Exception {
        Customer created = DatabaseTestSupport.createCustomer("Rahul Sharma");
        assertEquals("Rahul Sharma", customerService.findById(created.getCustomerId()).getName());
        assertEquals(created.getCustomerId(), customerService.findByMobile(created.getMobile()).getCustomerId());
        assertEquals(1, customerService.searchByName("rahul").size());
    }

    @Test
    void shouldRejectDuplicateMobileAndPointToExistingCustomer() throws Exception {
        Customer first = DatabaseTestSupport.createCustomer("Rahul Sharma");
        Customer duplicate = new Customer("Someone Else", LocalDate.of(1990, 1, 1), first.getMobile(), "Addr", "KYC");
        BusinessException error = assertThrows(BusinessException.class, () -> customerService.createCustomer(duplicate));
        assertTrue(error.getMessage().contains("customer ID " + first.getCustomerId()));
    }

    // ---------- submission ----------

    @Test
    void shouldMoveEligibleApplicationToUnderReviewAndStoreAssessment() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Eligible Customer");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        assertTrue(draft.getApplicationNumber().startsWith("LOAN-20261026-"));

        EligibilityResult result = applicationService.submit(draft.getApplicationNumber(), "USR01");
        assertTrue(result.isEligible());

        LoanApplication saved = applicationService.getByNumber(draft.getApplicationNumber());
        assertEquals(ApplicationStatus.UNDER_REVIEW, saved.getStatus());
        assertEquals(new BigDecimal("8884.88"), saved.getProposedEmi());
        assertEquals(0, new BigDecimal("46.2829").compareTo(saved.getFoirPercentage()));
        assertEquals(0, new BigDecimal("12").compareTo(saved.getAnnualInterestRate()));
        assertTrue(saved.getEligible());
        assertEquals(LocalDate.of(2026, 10, 26), saved.getSubmittedAt().toLocalDate());
    }

    @Test
    void shouldAutoRejectIneligibleApplicationThroughUnderReview() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Ineligible Customer");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "7000");

        EligibilityResult result = applicationService.submit(draft.getApplicationNumber(), "USR01");
        assertFalse(result.isEligible());

        LoanApplication saved = applicationService.getByNumber(draft.getApplicationNumber());
        assertEquals(ApplicationStatus.REJECTED, saved.getStatus());
        assertTrue(saved.getEligibilityReasons().contains("FOIR 52.95%"));

        List<ApplicationHistory> history = applicationService.getHistory(draft.getApplicationNumber());
        assertEquals(3, history.size());   // CREATED, SUBMITTED (DRAFT->UNDER_REVIEW), AUTO_REJECTED
        assertEquals(ApplicationStatus.UNDER_REVIEW, history.get(1).getNewStatus());
        assertEquals("AUTO_REJECTED", history.get(2).getAction());
        assertEquals(ApplicationStatus.REJECTED, history.get(2).getNewStatus());
    }

    @Test
    void shouldStoreEveryFailedReasonOnSubmission() throws Exception {
        Customer young = DatabaseTestSupport.createCustomer("Young Customer", LocalDate.of(2006, 1, 1));
        LoanApplication draft = DatabaseTestSupport.createDraft(young.getCustomerId(), LoanProduct.PERSONAL, "7000");
        EligibilityResult result = applicationService.submit(draft.getApplicationNumber(), "USR01");
        assertEquals(2, result.getFailedReasons().size());   // age 20 and FOIR
        String stored = applicationService.getByNumber(draft.getApplicationNumber()).getEligibilityReasons();
        assertTrue(stored.contains("age 20") && stored.contains("FOIR"));
    }

    @Test
    void shouldAllowEditOnlyInDraft() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Edit Customer");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        draft.setRequestedAmount(new BigDecimal("150000"));
        assertEquals(0, new BigDecimal("150000").compareTo(
                applicationService.editDraft(draft, "USR01").getRequestedAmount()));

        applicationService.submit(draft.getApplicationNumber(), "USR01");
        BusinessException error = assertThrows(BusinessException.class, () -> applicationService.editDraft(draft, "USR01"));
        assertTrue(error.getMessage().contains("cannot edit"));
    }

    // ---------- duplicate active application rule ----------

    @Test
    void shouldBlockSecondActiveApplicationForSameProductOnly() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Dup Customer");
        long id = customer.getCustomerId();
        DatabaseTestSupport.createDraft(id, LoanProduct.PERSONAL, "5000");
        assertThrows(BusinessException.class, () -> DatabaseTestSupport.createDraft(id, LoanProduct.PERSONAL, "5000"));
        // A different product is allowed
        DatabaseTestSupport.createDraft(id, LoanProduct.EDUCATION, "0");
    }

    @Test
    void shouldAllowNewApplicationAfterRejection() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Rejected Customer");
        LoanApplication first = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "7000");
        applicationService.submit(first.getApplicationNumber(), "USR01");   // auto-rejected
        LoanApplication second = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        assertEquals(ApplicationStatus.DRAFT, second.getStatus());
    }

    @Test
    void shouldBlockNewApplicationWhileInCreditApproval() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Credit Stage Customer");
        LoanApplication first = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        applicationService.submit(first.getApplicationNumber(), "USR01");
        reviewService.reviewerApprove(first.getApplicationNumber(), "REV01", null);
        assertThrows(BusinessException.class,
                () -> DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000"));
    }

    // ---------- reviewer decision and credit approval ----------

    @Test
    void shouldRunReviewerAndCreditApprovalAndGenerateForm() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Approved Customer");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        String number = draft.getApplicationNumber();
        applicationService.submit(number, "USR01");

        reviewService.reviewerApprove(number, "REV01", "Documents verified");
        LoanApplication reviewed = applicationService.getByNumber(number);
        assertEquals(ApplicationStatus.CREDIT_APPROVAL, reviewed.getStatus());
        assertEquals("REV01", reviewed.getReviewerCode());
        assertEquals(0, new BigDecimal("100000").compareTo(reviewed.getRequestedAmount()));   // retained
        assertEquals(12, reviewed.getTenureMonths());                                         // retained

        Path form = reviewService.creditApprove(number, "CRD01", "OK");
        LoanApplication approved = applicationService.getByNumber(number);
        assertEquals(ApplicationStatus.APPROVED, approved.getStatus());
        assertEquals(0, approved.getRequestedAmount().compareTo(approved.getApprovedAmount()));
        assertTrue(Files.exists(form));
        assertFalse(Files.exists(Path.of(form + ".tmp")));
        String text = Files.readString(form);
        assertTrue(text.contains(number) && text.contains("Approved Customer") && text.contains("1,00,000.00")
                && text.contains("8,884.88") && text.contains("CRD01") && text.contains("PAN: TEST"));
    }

    @Test
    void shouldRequireReasonForReviewerAndCreditRejection() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Reason Customer");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        String number = draft.getApplicationNumber();
        applicationService.submit(number, "USR01");

        BusinessException error = assertThrows(BusinessException.class, () -> reviewService.reviewerReject(number, "REV01", "  "));
        assertTrue(error.getMessage().contains("reason is required"));
        assertEquals(ApplicationStatus.UNDER_REVIEW, applicationService.getByNumber(number).getStatus());

        reviewService.reviewerApprove(number, "REV01", null);
        assertThrows(BusinessException.class, () -> reviewService.creditReject(number, "CRD01", ""));
        reviewService.creditReject(number, "CRD01", "Bureau score too low");
        LoanApplication rejected = applicationService.getByNumber(number);
        assertEquals(ApplicationStatus.REJECTED, rejected.getStatus());
        assertEquals("Bureau score too low", rejected.getCreditDecisionReason());
    }

    @Test
    void shouldRejectByReviewerWithReason() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Reviewer Reject");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        applicationService.submit(draft.getApplicationNumber(), "USR01");
        reviewService.reviewerReject(draft.getApplicationNumber(), "REV01", "Incomplete documents");
        LoanApplication rejected = applicationService.getByNumber(draft.getApplicationNumber());
        assertEquals(ApplicationStatus.REJECTED, rejected.getStatus());
        assertEquals("Incomplete documents", rejected.getDecisionReason());
    }

    @Test
    void shouldRejectInvalidStatusTransitions() throws Exception {
        Customer customer = DatabaseTestSupport.createCustomer("Transition Customer");
        LoanApplication draft = DatabaseTestSupport.createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000");
        String number = draft.getApplicationNumber();

        // DRAFT cannot be reviewed or credit approved
        assertThrows(BusinessException.class, () -> reviewService.reviewerApprove(number, "REV01", null));
        assertThrows(BusinessException.class, () -> reviewService.creditApprove(number, "CRD01", null));

        applicationService.submit(number, "USR01");
        // UNDER_REVIEW cannot be submitted again or credit approved
        assertThrows(BusinessException.class, () -> applicationService.submit(number, "USR01"));
        assertThrows(BusinessException.class, () -> reviewService.creditApprove(number, "CRD01", null));

        reviewService.reviewerReject(number, "REV01", "Not interested");
        // REJECTED is terminal
        assertThrows(BusinessException.class, () -> reviewService.reviewerApprove(number, "REV01", null));
        assertThrows(BusinessException.class, () -> applicationService.submit(number, "USR01"));
        assertEquals(ApplicationStatus.REJECTED, applicationService.getByNumber(number).getStatus());
    }
}
