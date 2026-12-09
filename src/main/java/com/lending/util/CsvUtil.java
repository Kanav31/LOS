package com.lending.util;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** Writes simple CSV files that open correctly in Excel. */
public final class CsvUtil {

    private CsvUtil() {
    }

    /**
     * Quotes a value when needed (RFC 4180):
     * values containing a comma, quote or line break are wrapped in quotes,
     * and every quote inside is doubled.  Sharma, "Raj" -> "Sharma, ""Raj"""
     */
    public static String escape(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuotes = value.contains(",") || value.contains("\"")
                || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    /**
     * Writes the header and rows to a temporary file first and then moves it into place,
     * so a crash half-way never leaves a half-written report with the final name.
     */
    public static void write(Path file, List<String> header, List<List<String>> rows) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tempFile = file.resolveSibling(file.getFileName() + ".tmp");
        try (BufferedWriter writer = Files.newBufferedWriter(tempFile)) {
            writer.write(toCsvLine(header));
            writer.newLine();
            for (List<String> row : rows) {
                writer.write(toCsvLine(row));
                writer.newLine();
            }
        }
        Files.move(tempFile, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static String toCsvLine(List<String> values) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                line.append(',');
            }
            line.append(escape(values.get(i)));
        }
        return line.toString();
    }
}
