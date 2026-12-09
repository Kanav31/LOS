package com.lending.dao;

import com.lending.model.Disbursement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;

/** SQL for the disbursements table. */
public class DisbursementDao {

    public long insert(Connection connection, Disbursement disbursement) throws SQLException {
        String sql = "INSERT INTO disbursements (application_id, reference, amount, disbursed_at, disbursed_by) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, disbursement.getApplicationId());
            statement.setString(2, disbursement.getReference());
            statement.setBigDecimal(3, disbursement.getAmount());
            statement.setObject(4, disbursement.getDisbursedAt());
            statement.setString(5, disbursement.getDisbursedBy());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public Disbursement findByApplicationId(Connection connection, long applicationId) throws SQLException {
        String sql = "SELECT disbursement_id, application_id, reference, amount, disbursed_at, disbursed_by "
                + "FROM disbursements WHERE application_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, applicationId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                Disbursement disbursement = new Disbursement();
                disbursement.setDisbursementId(resultSet.getLong("disbursement_id"));
                disbursement.setApplicationId(resultSet.getLong("application_id"));
                disbursement.setReference(resultSet.getString("reference"));
                disbursement.setAmount(resultSet.getBigDecimal("amount"));
                disbursement.setDisbursedAt(resultSet.getObject("disbursed_at", LocalDateTime.class));
                disbursement.setDisbursedBy(resultSet.getString("disbursed_by"));
                return disbursement;
            }
        }
    }

    public boolean referenceExists(Connection connection, String reference) throws SQLException {
        String sql = "SELECT 1 FROM disbursements WHERE reference = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, reference);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    /** Highest reference starting with the prefix (e.g. "DISB-20261207-"), or null. */
    public String findLatestReference(Connection connection, String prefix) throws SQLException {
        String sql = "SELECT MAX(reference) FROM disbursements WHERE reference LIKE ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, prefix + "%");
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getString(1);
            }
        }
    }
}
