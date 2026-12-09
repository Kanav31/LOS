package com.lending.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A simple table of report results: column headings plus rows of values.
 * One generic class is used for all six reports instead of one class per report.
 */
public class ReportTable {

    private final String title;
    private final List<String> columns;
    private final List<List<Object>> rows = new ArrayList<>();

    public ReportTable(String title, List<String> columns) {
        this.title = title;
        this.columns = new ArrayList<>(columns);
    }

    public void addRow(List<Object> row) {
        rows.add(new ArrayList<>(row));
    }

    public String getTitle() {
        return title;
    }

    public List<String> getColumns() {
        return new ArrayList<>(columns);
    }

    public List<List<Object>> getRows() {
        return rows;
    }

    public boolean isEmpty() {
        return rows.isEmpty();
    }
}
