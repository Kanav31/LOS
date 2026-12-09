package com.lending.dao;

import com.lending.model.Customer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * SQL for the customers table.
 * Every method receives the Connection from the service so that several DAO calls
 * can take part in the same transaction.
 */
public class CustomerDao {

    private static final String SELECT_COLUMNS =
            "SELECT customer_id, name, date_of_birth, mobile, address, kyc_details, created_at FROM customers ";

    public long insert(Connection connection, Customer customer) throws SQLException {
        String sql = "INSERT INTO customers (name, date_of_birth, mobile, address, kyc_details, created_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, customer.getName());
            statement.setObject(2, customer.getDateOfBirth());
            statement.setString(3, customer.getMobile());
            statement.setString(4, customer.getAddress());
            statement.setString(5, customer.getKycDetails());
            statement.setObject(6, customer.getCreatedAt());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    public Customer findById(Connection connection, long customerId) throws SQLException {
        return findOne(connection, SELECT_COLUMNS + "WHERE customer_id = ?", customerId);
    }

    /**
     * Same as findById but also locks the customer row until the transaction ends.
     * Used when creating an application so two parallel requests for the same
     * customer cannot both pass the "one active application per product" check.
     */
    public Customer findByIdForUpdate(Connection connection, long customerId) throws SQLException {
        return findOne(connection, SELECT_COLUMNS + "WHERE customer_id = ? FOR UPDATE", customerId);
    }

    public Customer findByMobile(Connection connection, String mobile) throws SQLException {
        return findOne(connection, SELECT_COLUMNS + "WHERE mobile = ?", mobile);
    }

    /** Case-insensitive "contains" search. The % signs are added to the parameter, not the SQL. */
    public List<Customer> searchByName(Connection connection, String namePart) throws SQLException {
        String sql = SELECT_COLUMNS + "WHERE LOWER(name) LIKE ? ORDER BY name";
        List<Customer> customers = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, "%" + namePart.toLowerCase() + "%");
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    customers.add(mapRow(resultSet));
                }
            }
        }
        return customers;
    }

    private Customer findOne(Connection connection, String sql, Object parameter) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, parameter);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? mapRow(resultSet) : null;
            }
        }
    }

    private Customer mapRow(ResultSet resultSet) throws SQLException {
        Customer customer = new Customer();
        customer.setCustomerId(resultSet.getLong("customer_id"));
        customer.setName(resultSet.getString("name"));
        customer.setDateOfBirth(resultSet.getObject("date_of_birth", LocalDate.class));
        customer.setMobile(resultSet.getString("mobile"));
        customer.setAddress(resultSet.getString("address"));
        customer.setKycDetails(resultSet.getString("kyc_details"));
        customer.setCreatedAt(resultSet.getObject("created_at", LocalDateTime.class));
        return customer;
    }
}
