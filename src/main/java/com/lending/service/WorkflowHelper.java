package com.lending.service;

import com.lending.dao.HistoryDao;
import com.lending.dao.LoanApplicationDao;
import com.lending.model.ApplicationHistory;
import com.lending.model.ApplicationStatus;
import com.lending.model.LoanApplication;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * Small shared steps used by every workflow operation, so that the rules are
 * written once:
 *   - load an application and lock it for the current transaction
 *   - check it is in the status the operation needs
 *   - change its status AND write the history row together
 */
class WorkflowHelper {

    private final LoanApplicationDao applicationDao = new LoanApplicationDao();
    private final HistoryDao historyDao = new HistoryDao();

    /** Loads the application with a row lock (SELECT ... FOR UPDATE), or fails if it does not exist. */
    LoanApplication lockApplication(Connection connection, String applicationNumber)
            throws BusinessException, SQLException {
        LoanApplication application = applicationDao.findByNumberForUpdate(connection, applicationNumber);
        if (application == null) {
            throw new BusinessException("Application " + applicationNumber + " was not found.");
        }
        return application;
    }

    /** Rejects the operation with a clear message if the application is not in the required status. */
    static void requireStatus(LoanApplication application, ApplicationStatus requiredStatus, String operation)
            throws BusinessException {
        if (application.getStatus() != requiredStatus) {
            throw new BusinessException("Invalid status transition: cannot " + operation + " application "
                    + application.getApplicationNumber() + " because it is in status " + application.getStatus()
                    + ". This is only allowed in status " + requiredStatus + ".");
        }
    }

    /**
     * Moves the application from transition.oldStatus to transition.newStatus and
     * records the history row. The UPDATE only matches if the status is still the
     * old one, so a stale status can never be overwritten.
     * Must be called inside the caller's transaction.
     */
    void changeStatus(Connection connection, ApplicationHistory transition) throws BusinessException, SQLException {
        boolean updated = applicationDao.updateStatus(connection, transition.getApplicationId(),
                transition.getOldStatus(), transition.getNewStatus());
        if (!updated) {
            throw new BusinessException("The application is no longer in status " + transition.getOldStatus()
                    + " (it was changed by another operation). Please refresh and try again.");
        }
        historyDao.insert(connection, transition);
    }

    /** Records a history row without a status change (for example, editing a DRAFT). */
    void addHistory(Connection connection, ApplicationHistory entry) throws SQLException {
        historyDao.insert(connection, entry);
    }
}
