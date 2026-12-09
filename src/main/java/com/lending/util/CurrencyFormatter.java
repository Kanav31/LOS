package com.lending.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Formats amounts with Indian digit grouping: the last 3 digits form one group,
 * every group before that has 2 digits.
 *
 *   50000      -> 50,000.00
 *   100000     -> 1,00,000.00
 *   12345678.5 -> 1,23,45,678.50
 *
 * Written by hand because java.text.DecimalFormat only supports one fixed group
 * size (it would print 12,345,678.50).
 */
public final class CurrencyFormatter {

    private static final int LAST_GROUP_SIZE = 3;
    private static final int OTHER_GROUP_SIZE = 2;

    private CurrencyFormatter() {
    }

    public static String formatIndian(BigDecimal amount) {
        if (amount == null) {
            return "-";
        }
        BigDecimal rounded = amount.setScale(2, RoundingMode.HALF_UP);
        String sign = rounded.signum() < 0 ? "-" : "";
        String plain = rounded.abs().toPlainString();          // e.g. "12345678.50"

        int dotIndex = plain.indexOf('.');
        String integerDigits = plain.substring(0, dotIndex);   // "12345678"
        String decimalDigits = plain.substring(dotIndex + 1);  // "50"

        return sign + groupIndian(integerDigits) + "." + decimalDigits;
    }

    /** Formats with an "INR " prefix, e.g. INR 1,00,000.00 */
    public static String formatInr(BigDecimal amount) {
        return amount == null ? "-" : "INR " + formatIndian(amount);
    }

    /** Formats a percentage with 2 decimals, e.g. 46.28% */
    public static String formatPercent(BigDecimal percent) {
        if (percent == null) {
            return "-";
        }
        return percent.setScale(2, RoundingMode.HALF_UP).toPlainString() + "%";
    }

    private static String groupIndian(String digits) {
        if (digits.length() <= LAST_GROUP_SIZE) {
            return digits;
        }
        String lastThree = digits.substring(digits.length() - LAST_GROUP_SIZE);
        String remaining = digits.substring(0, digits.length() - LAST_GROUP_SIZE);

        // Walk the remaining digits from right to left, adding a comma after every 2 digits.
        StringBuilder grouped = new StringBuilder();
        int digitsInGroup = 0;
        for (int i = remaining.length() - 1; i >= 0; i--) {
            if (digitsInGroup == OTHER_GROUP_SIZE) {
                grouped.insert(0, ',');
                digitsInGroup = 0;
            }
            grouped.insert(0, remaining.charAt(i));
            digitsInGroup++;
        }
        return grouped + "," + lastThree;
    }
}
