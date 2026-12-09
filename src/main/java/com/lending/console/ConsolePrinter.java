package com.lending.console;

import com.lending.model.ReportTable;
import com.lending.service.BusinessException;
import com.lending.util.CurrencyFormatter;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Shared helpers to print headings, label/value lines, tables and errors. */
public final class ConsolePrinter {

    private static final int HEADER_WIDTH = 60;
    private static final int LABEL_WIDTH = 24;
    private static final int MAX_CELL_WIDTH = 40;

    private ConsolePrinter() {
    }

    public static void header(String title) {
        String line = "=".repeat(HEADER_WIDTH);
        int padding = Math.max(0, (HEADER_WIDTH - title.length()) / 2);
        System.out.println();
        System.out.println(line);
        System.out.println(" ".repeat(padding) + title);
        System.out.println(line);
    }

    public static void subHeader(String title) {
        System.out.println();
        System.out.println("--- " + title + " ---");
    }

    public static void field(String label, Object value) {
        System.out.printf("%-" + LABEL_WIDTH + "s : %s%n", label, value == null ? "-" : value);
    }

    public static void success(String message) {
        System.out.println();
        System.out.println("SUCCESS: " + message);
    }

    public static void info(String message) {
        System.out.println(message);
    }

    /** Business errors are shown as written; technical errors are labelled as such. */
    public static void error(Exception e) {
        System.out.println();
        if (e instanceof BusinessException) {
            System.out.println("ERROR: " + e.getMessage());
        } else if (e instanceof SQLException) {
            System.out.println("DATABASE ERROR: " + e.getMessage());
            System.out.println("Nothing was saved for this operation.");
        } else {
            System.out.println("UNEXPECTED ERROR: " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** Prints a report. BigDecimal values are shown in Indian currency format and right-aligned. */
    public static void printReport(ReportTable report) {
        subHeader(report.getTitle());
        if (report.isEmpty()) {
            System.out.println("(no rows)");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        List<Boolean> numeric = new ArrayList<>();
        for (int i = 0; i < report.getColumns().size(); i++) {
            numeric.add(Boolean.FALSE);
        }
        for (List<Object> row : report.getRows()) {
            List<String> cells = new ArrayList<>();
            for (int i = 0; i < row.size(); i++) {
                Object value = row.get(i);
                if (value instanceof Number) {
                    numeric.set(i, Boolean.TRUE);
                }
                cells.add(value instanceof BigDecimal
                        ? CurrencyFormatter.formatIndian((BigDecimal) value)
                        : value == null ? "-" : value.toString());
            }
            rows.add(cells);
        }
        printTable(report.getColumns(), rows, numeric);
        System.out.println("(" + rows.size() + " row" + (rows.size() == 1 ? "" : "s") + ")");
    }

    /** Prints a simple left-aligned table. */
    public static void printTable(List<String> headers, List<List<String>> rows) {
        List<Boolean> numeric = new ArrayList<>();
        for (int i = 0; i < headers.size(); i++) {
            numeric.add(Boolean.FALSE);
        }
        printTable(headers, rows, numeric);
    }

    private static void printTable(List<String> headers, List<List<String>> rows, List<Boolean> rightAlign) {
        int[] widths = new int[headers.size()];
        for (int i = 0; i < headers.size(); i++) {
            widths[i] = headers.get(i).length();
            for (List<String> row : rows) {
                widths[i] = Math.max(widths[i], Math.min(MAX_CELL_WIDTH, row.get(i).length()));
            }
        }
        StringBuilder separator = new StringBuilder("+");
        for (int width : widths) {
            separator.append("-".repeat(width + 2)).append('+');
        }
        System.out.println(separator);
        System.out.println(formatRow(headers, widths, null));
        System.out.println(separator);
        for (List<String> row : rows) {
            System.out.println(formatRow(row, widths, rightAlign));
        }
        System.out.println(separator);
    }

    private static String formatRow(List<String> cells, int[] widths, List<Boolean> rightAlign) {
        StringBuilder line = new StringBuilder("|");
        for (int i = 0; i < cells.size(); i++) {
            String cell = cells.get(i);
            if (cell.length() > MAX_CELL_WIDTH) {
                cell = cell.substring(0, MAX_CELL_WIDTH - 3) + "...";
            }
            boolean right = rightAlign != null && rightAlign.get(i);
            String format = right ? "%" + widths[i] + "s" : "%-" + widths[i] + "s";
            line.append(' ').append(String.format(format, cell)).append(" |");
        }
        return line.toString();
    }
}
