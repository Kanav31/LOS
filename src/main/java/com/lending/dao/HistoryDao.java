package com.lending.dao;

import com.lending.model.ApplicationHistory;
import com.lending.model.ApplicationStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** SQL for the application_history (audit trail) table. */
public class HistoryDao {

    public void insert(Connection connection, ApplicationHistory history) throws SQLException {
        String sql = "INSERT INTO application_history "
                + "(application_id, action, old_status, new_status, performed_by, performed_at, remarks) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, history.getApplicationId());
            statement.setString(2, history.getAction());
            statement.setString(3, history.getOldStatus() == null ? null : history.getOldStatus().name());
            statement.setString(4, history.getNewStatus().name());
            statement.setString(5, history.getPerformedBy());
            statement.setObject(6, history.getPerformedAt());
            statement.setString(7, history.getRemarks());
            statement.executeUpdate();
        }
    }

    public List<ApplicationHistory> findByApplicationId(Connection connection, long applicationId) throws SQLException {
        String sql = "SELECT history_id, application_id, action, old_status, new_status, performed_by, "
                + "performed_at, remarks FROM application_history WHERE application_id = ? ORDER BY history_id";
        List<ApplicationHistory> entries = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, applicationId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    entries.add(mapRow(resultSet));
                }
            }
        }
        return entries;
    }

    private ApplicationHistory mapRow(ResultSet resultSet) throws SQLException {
        ApplicationHistory history = new ApplicationHistory();
        history.setHistoryId(resultSet.getLong("history_id"));
        history.setApplicationId(resultSet.getLong("application_id"));
        history.setAction(resultSet.getString("action"));
        String oldStatus = resultSet.getString("old_status");
        history.setOldStatus(oldStatus == null ? null : ApplicationStatus.valueOf(oldStatus));
        history.setNewStatus(ApplicationStatus.valueOf(resultSet.getString("new_status")));
        history.setPerformedBy(resultSet.getString("performed_by"));
        history.setPerformedAt(resultSet.getObject("performed_at", LocalDateTime.class));
        history.setRemarks(resultSet.getString("remarks"));
        return history;
    }
}
