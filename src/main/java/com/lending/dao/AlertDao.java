package com.lending.dao;

import com.lending.util.DatabaseUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

/** SQL for the system_alerts table. */
public class AlertDao {

    /**
     * Creates the alert only if this application does not already have one of this type.
     * Returns true if a new alert was created, false if it already existed.
     *
     * The SELECT avoids a needless failed INSERT in the normal case. The UNIQUE
     * (application_id, alert_type) constraint is the real guarantee: if two runs
     * race past the SELECT, the second INSERT fails with a duplicate-key error,
     * which we treat as "already exists".
     */
    public boolean insertIfAbsent(Connection connection, long applicationId, String alertType,
                                  LocalDateTime createdAt) throws SQLException {
        if (exists(connection, applicationId, alertType)) {
            return false;
        }
        String sql = "INSERT INTO system_alerts (application_id, alert_type, created_at) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, applicationId);
            statement.setString(2, alertType);
            statement.setObject(3, createdAt);
            statement.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (DatabaseUtil.isDuplicateKeyError(e)) {
                return false;
            }
            throw e;
        }
    }

    public boolean exists(Connection connection, long applicationId, String alertType) throws SQLException {
        String sql = "SELECT 1 FROM system_alerts WHERE application_id = ? AND alert_type = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, applicationId);
            statement.setString(2, alertType);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    public int countByType(Connection connection, String alertType) throws SQLException {
        String sql = "SELECT COUNT(*) FROM system_alerts WHERE alert_type = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, alertType);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }
}
