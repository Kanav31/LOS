package com.lending.console;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Scanner;

/**
 * Reads and checks keyboard input. Invalid input never crashes the program:
 * the user is told what is wrong and asked again.
 */
public class ConsoleInput {

    /** Upper bound for typed amounts (INR 100 crore), far above any product limit. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000000");
    private static final int MAX_TENURE_INPUT = 600;
    private static final int INVALID_CHOICE = -1;

    private final Scanner scanner;

    public ConsoleInput(Scanner scanner) {
        this.scanner = scanner;
    }

    /** Reads one trimmed line. If input ends (Ctrl+D / closed pipe) the program exits cleanly. */
    public String readLine(String prompt) {
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            System.out.println();
            System.out.println("Input closed. Exiting.");
            System.exit(0);   // the shutdown hook in Main stops the scheduler
        }
        return scanner.nextLine().trim();
    }

    public String readRequired(String prompt) {
        while (true) {
            String value = readLine(prompt);
            if (!value.isEmpty()) {
                return value;
            }
            System.out.println("  This field is required.");
        }
    }

    /** Returns null when the user just presses Enter. */
    public String readOptional(String prompt) {
        String value = readLine(prompt);
        return value.isEmpty() ? null : value;
    }

    /** Returns the menu number, or -1 if the input is not a number. */
    public int readMenuChoice() {
        String value = readLine("Enter your choice: ");
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return INVALID_CHOICE;
        }
    }

    public long readPositiveLong(String prompt) {
        while (true) {
            String value = readLine(prompt);
            try {
                long number = Long.parseLong(value);
                if (number > 0) {
                    return number;
                }
            } catch (NumberFormatException e) {
                // fall through to the message below
            }
            System.out.println("  Please enter a positive whole number.");
        }
    }

    /**
     * Whole number of months, or null if left blank. Zero and negative values are accepted
     * here on purpose: submission validation rejects them with a clear eligibility reason.
     */
    public Integer readOptionalTenure(String prompt) {
        while (true) {
            String value = readLine(prompt);
            if (value.isEmpty()) {
                return null;
            }
            try {
                int months = Integer.parseInt(value);
                if (Math.abs(months) <= MAX_TENURE_INPUT) {
                    return months;
                }
                System.out.println("  Tenure must be between -" + MAX_TENURE_INPUT + " and " + MAX_TENURE_INPUT + ".");
            } catch (NumberFormatException e) {
                System.out.println("  Tenure must be a whole number of months (no decimals).");
            }
        }
    }

    /**
     * Amount with at most 2 decimals, or null if left blank. Negative values are accepted so that
     * submission can show the matching eligibility reason (e.g. "income must be positive").
     */
    public BigDecimal readOptionalAmount(String prompt) {
        while (true) {
            String value = readLine(prompt).replace(",", "");
            if (value.isEmpty()) {
                return null;
            }
            try {
                BigDecimal amount = new BigDecimal(value);
                if (amount.scale() > 2) {
                    System.out.println("  Use at most 2 decimal places.");
                } else if (amount.abs().compareTo(MAX_AMOUNT) > 0) {
                    System.out.println("  Amount is too large.");
                } else {
                    return amount;
                }
            } catch (NumberFormatException e) {
                System.out.println("  Please enter a number, e.g. 100000 or 2500.50");
            }
        }
    }

    public LocalDate readDate(String prompt) {
        while (true) {
            String value = readLine(prompt);
            try {
                return LocalDate.parse(value);
            } catch (DateTimeParseException e) {
                System.out.println("  Please enter a valid date as yyyy-MM-dd, e.g. 1995-08-21.");
            }
        }
    }

    public boolean confirm(String prompt) {
        while (true) {
            String value = readLine(prompt + " (y/n): ").toLowerCase();
            if (value.equals("y") || value.equals("yes")) {
                return true;
            }
            if (value.equals("n") || value.equals("no")) {
                return false;
            }
            System.out.println("  Please answer y or n.");
        }
    }
}
