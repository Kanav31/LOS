package com.lending.service;

import com.lending.dao.CustomerDao;
import com.lending.dao.LoanApplicationDao;
import com.lending.model.ApplicationHistory;
import com.lending.model.ApplicationStatus;
import com.lending.model.Customer;
import com.lending.model.LoanApplication;
import com.lending.util.ApplicationFormGenerator;
import com.lending.util.BusinessDateUtil;
import com.lending.util.DatabaseUtil;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;

/**
 * Reviewer decision (UNDER_REVIEW -> CREDIT_APPROVAL or REJECTED) and
 * credit approval (CREDIT_APPROVAL -> APPROVED or REJECTED).
 * Each decision updates the application and its history in one transaction.
 * Approval never changes the requested amount or tenure.
 */
public class ReviewService {

    private static final int MAX_REASON_LENGTH = 500;

    private final LoanApplicationDao applicationDao = new LoanApplicationDao();
    private final CustomerDao customerDao = new CustomerDao();
    private final WorkflowHelper workflow = new WorkflowHelper();

    public void reviewerApprove(String applicationNumber, String reviewerCode, String remarks)
            throws BusinessException, SQLException {
        LoanApplicationService.requireUserCode(reviewerCode);
        checkLength(remarks);
        recordReviewerDecision(applicationNumber, reviewerCode, remarks, true);
    }

    public void reviewerReject(String applicationNumber, String reviewerCode, String reason)
            throws BusinessException, SQLException {
        LoanApplicationService.requireUserCode(reviewerCode);
        requireReason(reason);
        recordReviewerDecision(applicationNumber, reviewerCode, reason.trim(), false);
    }

    private void recordReviewerDecision(String applicationNumber, String reviewerCode, String reason,
                                        boolean approve) throws BusinessException, SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LoanApplication application = workflow.lockApplication(connection, applicationNumber);
                WorkflowHelper.requireStatus(application, ApplicationStatus.UNDER_REVIEW,
                        approve ? "approve (reviewer decision)" : "reject (reviewer decision)");
                LocalDateTime now = BusinessDateUtil.now();
                application.setReviewerCode(reviewerCode);
                application.setDecidedAt(now);
                application.setDecisionReason(reason);
                applicationDao.saveReviewerDecision(connection, application);

                ApplicationHistory transition = new ApplicationHistory(application.getApplicationId(),
                        approve ? ApplicationHistory.ACTION_REVIEW_APPROVED : ApplicationHistory.ACTION_REVIEW_REJECTED,
                        ApplicationStatus.UNDER_REVIEW,
                        approve ? ApplicationStatus.CREDIT_APPROVAL : ApplicationStatus.REJECTED,
                        reviewerCode, reason);
                transition.setPerformedAt(now);
                workflow.changeStatus(connection, transition);
                connection.commit();
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                throw e;
            }
        }
    }

    /**
     * Final credit approval: sets approved amount = requested amount, moves to APPROVED
     * and generates the Application Form.
     *
     * Order of steps (database and file kept consistent as far as possible):
     *   1. update the application + history (not yet committed)
     *   2. write the form to a .tmp file  -> if this fails, roll back, nothing is saved
     *   3. commit                          -> if this fails, delete the .tmp file
     *   4. rename .tmp to the final name   -> if this fails, the approval is saved and the
     *      form can be produced again with regenerateApplicationForm()
     * A database rollback cannot undo a file operation, which is why the file is only
     * given its final name after the commit.
     */
    public Path creditApprove(String applicationNumber, String approverCode, String remarks)
            throws BusinessException, SQLException {
        LoanApplicationService.requireUserCode(approverCode);
        checkLength(remarks);
        Path tempForm = null;
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LoanApplication application = workflow.lockApplication(connection, applicationNumber);
                WorkflowHelper.requireStatus(application, ApplicationStatus.CREDIT_APPROVAL, "credit approve");
                Customer customer = customerDao.findById(connection, application.getCustomerId());

                LocalDateTime now = BusinessDateUtil.now();
                application.setApprovedAmount(application.getRequestedAmount()); // full amount, never changed
                application.setCreditDecidedAt(now);
                application.setCreditDecidedBy(approverCode);
                application.setCreditDecisionReason(remarks);
                application.setApplicationFormPath(
                        ApplicationFormGenerator.finalPath(applicationNumber).toString());
                applicationDao.saveCreditDecision(connection, application);
                changeCreditStatus(connection, application, ApplicationStatus.APPROVED, now);

                application.setStatus(ApplicationStatus.APPROVED);
                tempForm = writeForm(application, customer);
                connection.commit();
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                ApplicationFormGenerator.deleteTempFile(tempForm);
                throw e;
            }
        }
        return publishForm(tempForm, applicationNumber);
    }

    public void creditReject(String applicationNumber, String approverCode, String reason)
            throws BusinessException, SQLException {
        LoanApplicationService.requireUserCode(approverCode);
        requireReason(reason);
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LoanApplication application = workflow.lockApplication(connection, applicationNumber);
                WorkflowHelper.requireStatus(application, ApplicationStatus.CREDIT_APPROVAL, "credit reject");
                LocalDateTime now = BusinessDateUtil.now();
                application.setCreditDecidedAt(now);
                application.setCreditDecidedBy(approverCode);
                application.setCreditDecisionReason(reason.trim());
                applicationDao.saveCreditDecision(connection, application);
                changeCreditStatus(connection, application, ApplicationStatus.REJECTED, now);
                connection.commit();
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                throw e;
            }
        }
    }

    /** Re-creates the form for an application that has passed credit approval (safe to repeat). */
    public Path regenerateApplicationForm(String applicationNumber) throws BusinessException, SQLException {
        LoanApplication application;
        Customer customer;
        try (Connection connection = DatabaseUtil.getConnection()) {
            application = applicationDao.findByNumber(connection, applicationNumber);
            if (application == null) {
                throw new BusinessException("Application " + applicationNumber + " was not found.");
            }
            if (application.getApprovedAmount() == null || application.getStatus() == ApplicationStatus.REJECTED) {
                throw new BusinessException("The Application Form exists only after credit approval. "
                        + "Current status: " + application.getStatus());
            }
            customer = customerDao.findById(connection, application.getCustomerId());
        }
        return publishForm(writeForm(application, customer), applicationNumber);
    }

    private void changeCreditStatus(Connection connection, LoanApplication application,
                                    ApplicationStatus newStatus, LocalDateTime now)
            throws BusinessException, SQLException {
        boolean approved = newStatus == ApplicationStatus.APPROVED;
        ApplicationHistory transition = new ApplicationHistory(application.getApplicationId(),
                approved ? ApplicationHistory.ACTION_CREDIT_APPROVED : ApplicationHistory.ACTION_CREDIT_REJECTED,
                ApplicationStatus.CREDIT_APPROVAL, newStatus, application.getCreditDecidedBy(),
                approved ? "Credit approved; Application Form generated" : application.getCreditDecisionReason());
        transition.setPerformedAt(now);
        workflow.changeStatus(connection, transition);
    }

    private Path writeForm(LoanApplication application, Customer customer) throws BusinessException {
        try {
            return ApplicationFormGenerator.writeTempFile(application, customer);
        } catch (IOException e) {
            throw new BusinessException("Application Form could not be generated (" + e.getMessage()
                    + "). Nothing was saved; please retry.", e);
        }
    }

    private Path publishForm(Path tempForm, String applicationNumber) throws BusinessException {
        try {
            return ApplicationFormGenerator.publish(tempForm);
        } catch (IOException e) {
            ApplicationFormGenerator.deleteTempFile(tempForm);
            throw new BusinessException("The decision for " + applicationNumber + " is saved, but the Application "
                    + "Form file could not be saved (" + e.getMessage() + "). Use 'Regenerate Application Form'.", e);
        }
    }

    private static void requireReason(String reason) throws BusinessException {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException("A rejection reason is required.");
        }
        checkLength(reason);
    }

    private static void checkLength(String text) throws BusinessException {
        if (text != null && text.length() > MAX_REASON_LENGTH) {
            throw new BusinessException("Reason/remarks must be at most " + MAX_REASON_LENGTH + " characters.");
        }
    }
}
