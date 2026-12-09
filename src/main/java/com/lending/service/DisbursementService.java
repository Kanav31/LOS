package com.lending.service;

import com.lending.dao.CustomerDao;
import com.lending.dao.DisbursementDao;
import com.lending.model.ApplicationHistory;
import com.lending.model.ApplicationStatus;
import com.lending.model.Disbursement;
import com.lending.model.LoanApplication;
import com.lending.util.BusinessDateUtil;
import com.lending.util.CurrencyFormatter;
import com.lending.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Simulated disbursement of an APPROVED application.
 *
 * Integrity is enforced twice:
 *   - in Java: status must be APPROVED, no earlier disbursement, reference unused
 *   - in MySQL: UNIQUE(application_id) and UNIQUE(reference) on the disbursements table
 * The Java checks give friendly messages; the constraints are the real guarantee.
 */
public class DisbursementService {

    private static final String REFERENCE_PREFIX = "DISB-";
    private static final String REFERENCE_PATTERN = "[A-Za-z0-9-]{3,30}";

    private final DisbursementDao disbursementDao = new DisbursementDao();
    private final CustomerDao customerDao = new CustomerDao();
    private final WorkflowHelper workflow = new WorkflowHelper();

    /** Disburses the full approved amount. Pass a blank reference to have one generated. */
    public DisbursementConfirmation disburse(String applicationNumber, String reference, String userCode)
            throws BusinessException, SQLException {
        return disburse(applicationNumber, reference, userCode, false);
    }

    /**
     * Same as above. When simulateFailure is true, an error is thrown AFTER the disbursement
     * row is inserted and BEFORE the status/history updates, to demonstrate that the rollback
     * removes the inserted row as well (the "controlled transaction failure" scenario).
     *
     * All steps run in ONE transaction:
     *   1. lock + validate status   2. check no earlier disbursement   3. insert disbursement
     *   4. APPROVED -> DISBURSED     5. insert history                  6. commit
     */
    public DisbursementConfirmation disburse(String applicationNumber, String reference, String userCode,
                                             boolean simulateFailure) throws BusinessException, SQLException {
        LoanApplicationService.requireUserCode(userCode);
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LoanApplication application = workflow.lockApplication(connection, applicationNumber);
                checkCanDisburse(connection, application);

                LocalDateTime now = BusinessDateUtil.now();
                Disbursement disbursement = new Disbursement();
                disbursement.setApplicationId(application.getApplicationId());
                disbursement.setReference(chooseReference(connection, reference, now.toLocalDate()));
                disbursement.setAmount(application.getApprovedAmount());     // always the full amount
                disbursement.setDisbursedAt(now);
                disbursement.setDisbursedBy(userCode);
                disbursement.setDisbursementId(disbursementDao.insert(connection, disbursement));
                if (simulateFailure) {
                    throw new IllegalStateException("Simulated failure after inserting the disbursement "
                            + "(rollback demonstration).");
                }

                markDisbursed(connection, disbursement);
                connection.commit();

                String customerName = customerDao.findById(connection, application.getCustomerId()).getName();
                return new DisbursementConfirmation(application.getApplicationNumber(), customerName, disbursement);
            } catch (SQLException e) {
                DatabaseUtil.rollback(connection);
                if (DatabaseUtil.isDuplicateKeyError(e)) {
                    throw constraintViolationMessage(e);
                }
                throw e;
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                throw e;
            }
        }
    }

    /** APPROVED -> DISBURSED plus the history row, inside the caller's transaction. */
    private void markDisbursed(Connection connection, Disbursement disbursement)
            throws BusinessException, SQLException {
        ApplicationHistory transition = new ApplicationHistory(disbursement.getApplicationId(),
                ApplicationHistory.ACTION_DISBURSED, ApplicationStatus.APPROVED, ApplicationStatus.DISBURSED,
                disbursement.getDisbursedBy(), "Reference " + disbursement.getReference() + ", amount "
                + CurrencyFormatter.formatInr(disbursement.getAmount()));
        transition.setPerformedAt(disbursement.getDisbursedAt());
        workflow.changeStatus(connection, transition);
    }

    /** The disbursement of an application, or null if it has not been disbursed. */
    public Disbursement findByApplicationId(long applicationId) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return disbursementDao.findByApplicationId(connection, applicationId);
        }
    }

    private void checkCanDisburse(Connection connection, LoanApplication application)
            throws BusinessException, SQLException {
        Disbursement existing = disbursementDao.findByApplicationId(connection, application.getApplicationId());
        if (existing != null) {
            throw new BusinessException("Application " + application.getApplicationNumber()
                    + " has already been disbursed (reference " + existing.getReference()
                    + "). An application can be disbursed only once.");
        }
        WorkflowHelper.requireStatus(application, ApplicationStatus.APPROVED, "disburse");
        if (application.getApprovedAmount() == null || application.getApprovedAmount().signum() <= 0) {
            throw new BusinessException("Application " + application.getApplicationNumber()
                    + " has no approved amount.");
        }
    }

    /** Uses the reference the user typed, or generates DISB-yyyyMMdd-NNNN when left blank. */
    private String chooseReference(Connection connection, String requested, LocalDate date)
            throws BusinessException, SQLException {
        if (requested == null || requested.isBlank()) {
            String prefix = REFERENCE_PREFIX + date.format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
            String latest = disbursementDao.findLatestReference(connection, prefix);
            int next = latest == null ? 1 : Integer.parseInt(latest.substring(prefix.length())) + 1;
            return prefix + String.format("%04d", next);
        }
        String reference = requested.trim().toUpperCase();
        if (!reference.matches(REFERENCE_PATTERN)) {
            throw new BusinessException("Reference must be 3-30 characters: letters, digits or '-'.");
        }
        if (disbursementDao.referenceExists(connection, reference)) {
            throw new BusinessException("Disbursement reference " + reference
                    + " is already used. References must be globally unique.");
        }
        return reference;
    }

    /** If a UNIQUE constraint fires (e.g. two users at once), explain which rule was broken. */
    private BusinessException constraintViolationMessage(SQLException e) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("uq_disbursements_reference")) {
            return new BusinessException("Disbursement reference is already used (database constraint).", e);
        }
        return new BusinessException("This application has already been disbursed (database constraint).", e);
    }
}
