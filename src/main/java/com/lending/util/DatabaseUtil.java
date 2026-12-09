package com.lending.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/** Opens JDBC connections and holds small JDBC helpers shared by services. */
public final class DatabaseUtil {

    /** MySQL error code for "Duplicate entry ... for key ..." (unique constraint violation). */
    private static final int MYSQL_DUPLICATE_KEY_ERROR = 1062;

    /** Tables the application needs. Checked once at startup. */
    private static final String[] REQUIRED_TABLES = {
        "customers", "loan_applications", "disbursements", "application_history",
        "system_alerts", "utility_runs", "NG_CORE_BANKING"
    };

    private DatabaseUtil() {
    }

    /**
     * A new connection for each operation. The caller closes it with try-with-resources.
     * (A connection pool is not needed for a single-user console application.)
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(
                AppConfig.getString("db.url"),
                AppConfig.getString("db.username"),
                AppConfig.getOptionalString("db.password"));
    }

    /**
     * Undo everything done in the current transaction.
     * If the rollback itself fails we print a warning but do not hide the original error,
     * which the caller re-throws.
     */
    public static void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException rollbackError) {
            System.err.println("WARNING: rollback failed: " + rollbackError.getMessage());
        }
    }

    /** True when the error was caused by a UNIQUE constraint. */
    public static boolean isDuplicateKeyError(SQLException e) {
        return e.getErrorCode() == MYSQL_DUPLICATE_KEY_ERROR;
    }

    /** Fails with a helpful message if the database is unreachable or schema.sql was not run. */
    public static void verifySchema() throws SQLException {
        try (Connection connection = getConnection();
             Statement statement = connection.createStatement()) {
            for (String table : REQUIRED_TABLES) {
                try {
                    statement.executeQuery("SELECT 1 FROM " + table + " LIMIT 1").close();
                } catch (SQLException e) {
                    throw new SQLException("Table " + table + " is missing. Run sql/schema.sql first.", e);
                }
            }
        }
    }
}
