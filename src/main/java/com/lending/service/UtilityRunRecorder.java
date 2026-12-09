package com.lending.service;

import com.lending.dao.UtilityRunDao;
import com.lending.model.UtilityRun;
import com.lending.util.BusinessDateUtil;
import com.lending.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Writes the start and end of every utility execution to utility_runs.
 * Each write is committed on its own, so a run that fails half-way is still logged.
 * Run timestamps use the real system clock (when it actually ran); business_date
 * records which business date it ran for.
 */
public class UtilityRunRecorder {

    private final UtilityRunDao utilityRunDao = new UtilityRunDao();

    public UtilityRun start(String utilityName, String triggeredBy) {
        UtilityRun run = new UtilityRun();
        run.setUtilityName(utilityName);
        run.setTriggeredBy(triggeredBy);
        run.setBusinessDate(BusinessDateUtil.today());
        run.setStartedAt(LocalDateTime.now().withNano(0));
        run.setResult(UtilityRun.RESULT_RUNNING);
        try (Connection connection = DatabaseUtil.getConnection()) {
            run.setRunId(utilityRunDao.insertStarted(connection, run));
        } catch (SQLException e) {
            // The utility still runs; we only lose the log row, and we say so.
            System.err.println("WARNING: could not record start of " + utilityName + ": " + e.getMessage());
        }
        return run;
    }

    /** Most recent executions of both utilities, newest first. */
    public List<UtilityRun> findRecentRuns(int limit) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return utilityRunDao.findRecent(connection, limit);
        }
    }

    public void complete(UtilityRun run) {
        run.setCompletedAt(LocalDateTime.now().withNano(0));
        if (run.getRunId() == 0) {
            return;   // start was not recorded (warning already printed)
        }
        try (Connection connection = DatabaseUtil.getConnection()) {
            utilityRunDao.updateCompleted(connection, run);
        } catch (SQLException e) {
            System.err.println("WARNING: could not record completion of run " + run.getRunId() + ": " + e.getMessage());
        }
    }
}
