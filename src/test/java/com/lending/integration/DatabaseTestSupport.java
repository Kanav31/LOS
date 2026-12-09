package com.lending.integration;

import com.lending.model.Customer;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import com.lending.service.BusinessException;
import com.lending.service.CustomerService;
import com.lending.service.LoanApplicationService;
import com.lending.service.ReviewService;
import com.lending.util.DatabaseUtil;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
 * Helpers for the database integration tests.
 *
 * These tests use their own database, lending_test_db (see src/test/resources/application.properties).
 * resetSchema() drops and recreates its tables, and refuses to run against any database whose
 * name does not contain "test", so the real lending_db can never be wiped by a test.
 * If MySQL is not reachable, the integration tests are SKIPPED (not failed).
 */
final class DatabaseTestSupport {

    private static final String[] TABLES_CHILD_FIRST = {
        "NG_CORE_BANKING", "system_alerts", "application_history", "disbursements",
        "loan_applications", "customers", "utility_runs"
    };

    private static int mobileCounter = 0;

    private DatabaseTestSupport() {
    }

    static boolean isDatabaseAvailable() {
        try (Connection connection = DatabaseUtil.getConnection()) {
            return connection.isValid(2);
        } catch (SQLException e) {
            System.err.println("Integration tests skipped - database not available: " + e.getMessage());
            return false;
        }
    }

    /** Drops all tables in the TEST database and runs sql/schema.sql again. */
    static void resetSchema() throws SQLException, IOException {
        try (Connection connection = DatabaseUtil.getConnection();
             Statement statement = connection.createStatement()) {
            String database = connection.getCatalog();
            if (database == null || !database.contains("test")) {
                throw new IllegalStateException("Refusing to reset non-test database: " + database);
            }
            for (String table : TABLES_CHILD_FIRST) {
                statement.execute("DROP TABLE IF EXISTS " + table);
            }
        }
        runSqlFile(Paths.get("sql", "schema.sql"));
    }

    /** Runs a .sql file: full-line comments are removed, statements end with ';' at end of line. */
    static void runSqlFile(Path file) throws SQLException, IOException {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : Files.readAllLines(file)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("--")) {
                continue;
            }
            current.append(line).append('\n');
            if (trimmed.endsWith(";")) {
                statements.add(current.substring(0, current.lastIndexOf(";")));
                current = new StringBuilder();
            }
        }
        try (Connection connection = DatabaseUtil.getConnection();
             Statement statement = connection.createStatement()) {
            for (String sql : statements) {
                statement.execute(sql);
            }
        }
    }

    /** Creates a valid customer (age 30 on the test business date) with a unique mobile. */
    static Customer createCustomer(String name) throws BusinessException, SQLException {
        return createCustomer(name, LocalDate.of(1996, 1, 1));
    }

    static Customer createCustomer(String name, LocalDate dateOfBirth) throws BusinessException, SQLException {
        mobileCounter++;
        String mobile = String.format("98%08d", mobileCounter);
        return new CustomerService().createCustomer(
                new Customer(name, dateOfBirth, mobile, "1 Test Street, Test City", "PAN: TEST" + mobileCounter));
    }

    /** Creates a DRAFT for the PDF worked example: 1,00,000 / 12 months / income 30,000. */
    static LoanApplication createDraft(long customerId, LoanProduct product, String obligations)
            throws BusinessException, SQLException {
        LoanApplication draft = new LoanApplication();
        draft.setCustomerId(customerId);
        draft.setProduct(product);
        draft.setBranchCode("BR001");
        draft.setRequestedAmount(new BigDecimal(product == LoanProduct.PERSONAL ? "100000" : "200000"));
        draft.setTenureMonths(12);
        draft.setMonthlyIncome(new BigDecimal("30000"));
        draft.setExistingMonthlyObligations(new BigDecimal(obligations));
        draft.setCreatedBy("USR01");
        return new LoanApplicationService().createDraft(draft);
    }

    /** Creates a customer and walks a PERSONAL application all the way to APPROVED. Returns its number. */
    static String createApprovedApplication(String customerName) throws BusinessException, SQLException {
        Customer customer = createCustomer(customerName);
        String number = createDraft(customer.getCustomerId(), LoanProduct.PERSONAL, "5000").getApplicationNumber();
        new LoanApplicationService().submit(number, "USR01");
        ReviewService reviewService = new ReviewService();
        reviewService.reviewerApprove(number, "REV01", null);
        reviewService.creditApprove(number, "CRD01", null);
        return number;
    }

    static int countRows(String sql, Object... parameters) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /** Runs one fixed (test-written) SQL statement directly, bypassing all Java checks. */
    static void runSql(String sql) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    /** Test-only shortcut to back-date a submission, used for the 2-day / 3-day overdue cases. */
    static void setSubmittedAt(String applicationNumber, LocalDateTime submittedAt) throws SQLException {
        try (Connection connection = DatabaseUtil.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE loan_applications SET submitted_at = ? WHERE application_number = ?")) {
            statement.setObject(1, submittedAt);
            statement.setString(2, applicationNumber);
            statement.executeUpdate();
        }
    }
}
