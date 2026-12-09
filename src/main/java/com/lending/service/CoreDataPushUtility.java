package com.lending.service;

import com.lending.dao.CoreBankingDao;
import com.lending.dao.CustomerDao;
import com.lending.dao.DisbursementDao;
import com.lending.dao.LoanApplicationDao;
import com.lending.model.ApplicationHistory;
import com.lending.model.ApplicationStatus;
import com.lending.model.CoreBankingRecord;
import com.lending.model.Customer;
import com.lending.model.Disbursement;
import com.lending.model.LoanApplication;
import com.lending.model.UtilityRun;
import com.lending.util.BusinessDateUtil;
import com.lending.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * CoreDataPush: copies every disbursed loan into NG_CORE_BANKING and moves it to EXIT.
 *
 * How it guarantees "no missed records and no duplicates":
 *   - It is driven by STATUS, not by time: every run picks up ALL applications still in
 *     DISBURSED (or CORE_BANKING_PUSH), so anything missed earlier - a failure, a crash,
 *     the app being closed - is picked up by the next run, including after a restart.
 *   - Each application is pushed in its own transaction: status DISBURSED -> CORE_BANKING_PUSH,
 *     insert into NG_CORE_BANKING, status -> EXIT, history rows. Commit all or roll back all.
 *     After a rollback the application is still DISBURSED and is retried next time.
 *   - The application row is locked (SELECT ... FOR UPDATE) and its status re-checked, so two
 *     runs can never process the same application at once.
 *   - UNIQUE(ApplicationID) on NG_CORE_BANKING makes a duplicate impossible even if the code
 *     had a bug. If a row already exists, it is accepted only if it matches the loan exactly.
 */
public class CoreDataPushUtility {

    public static final String UTILITY_NAME = "CORE_DATA_PUSH";
    private static final String SYSTEM_USER = "CORE_PUSH";

    private final LoanApplicationDao applicationDao = new LoanApplicationDao();
    private final CustomerDao customerDao = new CustomerDao();
    private final DisbursementDao disbursementDao = new DisbursementDao();
    private final CoreBankingDao coreBankingDao = new CoreBankingDao();
    private final WorkflowHelper workflow = new WorkflowHelper();
    private final UtilityRunRecorder recorder = new UtilityRunRecorder();

    /**
     * Pushes every waiting application. Scheduled runs with nothing to do are not logged,
     * otherwise utility_runs would get a row every 30 seconds. Manual runs are always logged.
     * Returns null for an unlogged idle scheduled run.
     */
    public synchronized UtilityRun run(String triggeredBy) {
        List<Long> candidates;
        try (Connection connection = DatabaseUtil.getConnection()) {
            candidates = applicationDao.findIdsForCoreBankingPush(connection);
        } catch (SQLException e) {
            UtilityRun failed = recorder.start(UTILITY_NAME, triggeredBy);
            failed.setResult(UtilityRun.RESULT_FAILED);
            failed.setErrorMessage("Could not read pending applications: " + e.getMessage());
            recorder.complete(failed);
            return failed;
        }
        if (candidates.isEmpty() && UtilityRun.TRIGGER_SCHEDULER.equals(triggeredBy)) {
            return null;
        }

        UtilityRun run = recorder.start(UTILITY_NAME, triggeredBy);
        int pushed = 0;
        List<String> errors = new ArrayList<>();
        for (Long applicationId : candidates) {
            try {
                if (pushApplication(applicationId)) {
                    pushed++;
                }
            } catch (Exception e) {
                // One bad application must not stop the others; it stays DISBURSED and is retried.
                errors.add("Application ID " + applicationId + ": " + e.getMessage());
            }
        }
        run.setApplicationsProcessed(pushed);
        run.setResult(chooseResult(pushed, errors.size()));
        run.setErrorMessage(errors.isEmpty() ? null : String.join(" | ", errors));
        recorder.complete(run);
        return run;
    }

    /** Pushes one application in its own transaction. Returns false if another run already did it. */
    boolean pushApplication(long applicationId) throws BusinessException, SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            connection.setAutoCommit(false);
            try {
                LoanApplication application = applicationDao.findByIdForUpdate(connection, applicationId);
                if (application == null || !isWaitingForPush(application.getStatus())) {
                    connection.rollback();   // nothing to do: releases the lock
                    return false;
                }
                Customer customer = customerDao.findById(connection, application.getCustomerId());
                Disbursement disbursement = disbursementDao.findByApplicationId(connection, applicationId);
                CoreBankingRecord record = buildRecord(application, customer, disbursement);

                LocalDateTime now = BusinessDateUtil.now();
                record.setPushedAt(now);
                if (application.getStatus() == ApplicationStatus.DISBURSED) {
                    changeStatus(connection, application, ApplicationStatus.CORE_BANKING_PUSH, now);
                }
                String remarks = insertOrVerify(connection, record, application.getApplicationNumber());
                ApplicationHistory exit = new ApplicationHistory(applicationId,
                        ApplicationHistory.ACTION_CORE_PUSH_COMPLETED, ApplicationStatus.CORE_BANKING_PUSH,
                        ApplicationStatus.EXIT, SYSTEM_USER, remarks);
                exit.setPerformedAt(now);
                workflow.changeStatus(connection, exit);

                connection.commit();
                return true;
            } catch (Exception e) {
                DatabaseUtil.rollback(connection);
                throw e;
            }
        }
    }

    private static boolean isWaitingForPush(ApplicationStatus status) {
        return status == ApplicationStatus.DISBURSED || status == ApplicationStatus.CORE_BANKING_PUSH;
    }

    private void changeStatus(Connection connection, LoanApplication application,
                              ApplicationStatus newStatus, LocalDateTime now) throws BusinessException, SQLException {
        ApplicationHistory started = new ApplicationHistory(application.getApplicationId(),
                ApplicationHistory.ACTION_CORE_PUSH_STARTED, application.getStatus(), newStatus,
                SYSTEM_USER, "Pushing to NG_CORE_BANKING");
        started.setPerformedAt(now);
        workflow.changeStatus(connection, started);
    }

    /** Inserts the record, or - if one already exists - checks it describes the same loan. */
    private String insertOrVerify(Connection connection, CoreBankingRecord record, String applicationNumber)
            throws BusinessException, SQLException {
        CoreBankingRecord existing = coreBankingDao.findByApplicationId(connection, record.getApplicationId());
        if (existing == null) {
            coreBankingDao.insert(connection, record);
            return "Record inserted into NG_CORE_BANKING";
        }
        if (!existing.matchesLoanDetails(record)) {
            throw new BusinessException("NG_CORE_BANKING already holds a DIFFERENT record for " + applicationNumber
                    + " (customer/amount/date mismatch). Left as is for manual investigation.");
        }
        return "Matching record already present in NG_CORE_BANKING; verified";
    }

    /** Collects the core banking fields and refuses to push incomplete data. */
    private CoreBankingRecord buildRecord(LoanApplication application, Customer customer, Disbursement disbursement)
            throws BusinessException {
        String number = application.getApplicationNumber();
        if (customer == null) {
            throw new BusinessException("Customer of " + number + " not found; cannot push.");
        }
        if (disbursement == null) {
            throw new BusinessException("No disbursement found for " + number + "; cannot push.");
        }
        if (application.getApprovedAmount() == null) {
            throw new BusinessException("Approved amount missing for " + number + "; cannot push.");
        }
        CoreBankingRecord record = new CoreBankingRecord();
        record.setCustomerId(customer.getCustomerId());
        record.setApplicationId(application.getApplicationId());
        record.setCustomerName(customer.getName());
        record.setAddress(customer.getAddress());
        record.setDateOfBirth(customer.getDateOfBirth());
        record.setKycDetails(customer.getKycDetails());
        record.setApprovedAmount(application.getApprovedAmount());
        record.setDisbursedAmount(disbursement.getAmount());
        record.setDisbursedDate(disbursement.getDisbursedAt().toLocalDate());
        return record;
    }

    private static String chooseResult(int succeeded, int failed) {
        if (failed == 0) {
            return UtilityRun.RESULT_SUCCESS;
        }
        return succeeded > 0 ? UtilityRun.RESULT_PARTIAL : UtilityRun.RESULT_FAILED;
    }
}
