package com.lending.dao;

import com.lending.model.ReportTable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs the six SQL reports.
 *
 * The SQL is NOT copied into Java. It is read from reports.sql (packaged on the
 * classpath by Maven), where each query starts with a marker line "-- [name]".
 * This guarantees that reports.sql and the application always run the same SQL.
 * All aggregation (COUNT, SUM, GROUP BY, HAVING) happens in the database.
 */
public class ReportDao {

    private static final String REPORTS_FILE = "reports.sql";
    private static final String MARKER_START = "-- [";

    private final Map<String, String> queries;

    public ReportDao() {
        this.queries = loadQueries();
    }

    /** Runs the named query with the given parameters and returns all rows. */
    public ReportTable run(Connection connection, String queryName, String title, Object... parameters)
            throws SQLException {
        String sql = getQuery(queryName);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setObject(i + 1, parameters[i]);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                return toReportTable(resultSet, title);
            }
        }
    }

    public String getQuery(String queryName) {
        String sql = queries.get(queryName);
        if (sql == null) {
            throw new IllegalStateException("Query [" + queryName + "] not found in " + REPORTS_FILE);
        }
        return sql;
    }

    private ReportTable toReportTable(ResultSet resultSet, String title) throws SQLException {
        ResultSetMetaData metaData = resultSet.getMetaData();
        List<String> columns = new ArrayList<>();
        for (int i = 1; i <= metaData.getColumnCount(); i++) {
            columns.add(metaData.getColumnLabel(i));   // the "AS `...`" alias
        }
        ReportTable table = new ReportTable(title, columns);
        while (resultSet.next()) {
            List<Object> row = new ArrayList<>();
            for (int i = 1; i <= columns.size(); i++) {
                row.add(resultSet.getObject(i));
            }
            table.addRow(row);
        }
        return table;
    }

    /** Splits reports.sql into named queries. Full-line comments are skipped. */
    private static Map<String, String> loadQueries() {
        Map<String, String> loaded = new HashMap<>();
        try (InputStream input = ReportDao.class.getClassLoader().getResourceAsStream(REPORTS_FILE)) {
            if (input == null) {
                throw new IllegalStateException(REPORTS_FILE + " was not found on the classpath");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            String currentName = null;
            StringBuilder currentSql = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.startsWith(MARKER_START)) {
                    saveQuery(loaded, currentName, currentSql);
                    currentName = trimmed.substring(MARKER_START.length(), trimmed.indexOf(']'));
                    currentSql = new StringBuilder();
                } else if (currentName != null && !trimmed.startsWith("--")) {
                    currentSql.append(line).append('\n');
                }
            }
            saveQuery(loaded, currentName, currentSql);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + REPORTS_FILE + ": " + e.getMessage(), e);
        }
        return loaded;
    }

    private static void saveQuery(Map<String, String> queries, String name, StringBuilder sql) {
        if (name == null) {
            return;
        }
        String text = sql.toString().trim();
        if (text.endsWith(";")) {
            text = text.substring(0, text.length() - 1);
        }
        queries.put(name, text);
    }
}
