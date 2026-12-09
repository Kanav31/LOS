package com.lending.dao;

import com.lending.model.UtilityRun;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** SQL for the utility_runs execution log. */
public class UtilityRunDao {

    /** Inserts a RUNNING row and returns its run_id. */
    public long insertStarted(Connection connection, UtilityRun run) throws SQLException {
        String sql = "INSERT INTO utility_runs (utility_name, triggered_by, business_date, started_at, result) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, run.getUtilityName());
            statement.setString(2, run.getTriggeredBy());
            statement.setObject(3, run.getBusinessDate());
            statement.setObject(4, run.getStartedAt());
            statement.setString(5, UtilityRun.RESULT_RUNNING);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    /** Fills in the completion details of a run. */
    public void updateCompleted(Connection connection, UtilityRun run) throws SQLException {
        String sql = "UPDATE utility_runs SET completed_at = ?, result = ?, applications_processed = ?, "
                + "alerts_created = ?, output_file = ?, error_message = ? WHERE run_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, run.getCompletedAt());
            statement.setString(2, run.getResult());
            statement.setInt(3, run.getApplicationsProcessed());
            statement.setInt(4, run.getAlertsCreated());
            statement.setString(5, run.getOutputFile());
            statement.setString(6, run.getErrorMessage());
            statement.setLong(7, run.getRunId());
            statement.executeUpdate();
        }
    }

    public List<UtilityRun> findRecent(Connection connection, int limit) throws SQLException {
        String sql = "SELECT run_id, utility_name, triggered_by, business_date, started_at, completed_at, result, "
                + "applications_processed, alerts_created, output_file, error_message "
                + "FROM utility_runs ORDER BY run_id DESC LIMIT ?";
        List<UtilityRun> runs = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, limit);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    runs.add(mapRow(resultSet));
                }
            }
        }
        return runs;
    }

    private UtilityRun mapRow(ResultSet resultSet) throws SQLException {
        UtilityRun run = new UtilityRun();
        run.setRunId(resultSet.getLong("run_id"));
        run.setUtilityName(resultSet.getString("utility_name"));
        run.setTriggeredBy(resultSet.getString("triggered_by"));
        run.setBusinessDate(resultSet.getObject("business_date", LocalDate.class));
        run.setStartedAt(resultSet.getObject("started_at", LocalDateTime.class));
        run.setCompletedAt(resultSet.getObject("completed_at", LocalDateTime.class));
        run.setResult(resultSet.getString("result"));
        run.setApplicationsProcessed(resultSet.getInt("applications_processed"));
        run.setAlertsCreated(resultSet.getInt("alerts_created"));
        run.setOutputFile(resultSet.getString("output_file"));
        run.setErrorMessage(resultSet.getString("error_message"));
        return run;
    }
}
