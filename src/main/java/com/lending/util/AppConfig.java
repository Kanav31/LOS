package com.lending.util;

import com.lending.model.LoanProduct;
import com.lending.model.ProductRules;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * Reads configuration from application.properties.
 *
 * Lookup order for every key (later wins):
 *   1. application.properties on the classpath (defaults, committed to git)
 *   2. application-local.properties in the working folder (local passwords, git-ignored)
 *   3. JVM system property, e.g. -Dbusiness.date=2026-10-26
 */
public final class AppConfig {

    private static final String CONFIG_FILE = "application.properties";
    private static final String LOCAL_OVERRIDE_FILE = "application-local.properties";

    private static Properties properties;

    private AppConfig() {
    }

    /** Loads (or reloads) the configuration files. */
    public static synchronized void load() {
        Properties loaded = new Properties();
        try (InputStream input = AppConfig.class.getClassLoader().getResourceAsStream(CONFIG_FILE)) {
            if (input == null) {
                throw new IllegalStateException(CONFIG_FILE + " was not found on the classpath.");
            }
            loaded.load(input);
            Path localFile = Paths.get(LOCAL_OVERRIDE_FILE);
            if (Files.exists(localFile)) {
                try (Reader reader = Files.newBufferedReader(localFile)) {
                    loaded.load(reader);
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not read configuration: " + e.getMessage(), e);
        }
        properties = loaded;
    }

    private static synchronized Properties getProperties() {
        if (properties == null) {
            load();
        }
        return properties;
    }

    /** Returns the value, or an empty string if the key is missing. */
    public static String getOptionalString(String key) {
        String value = System.getProperty(key, getProperties().getProperty(key));
        return value == null ? "" : value.trim();
    }

    /** Returns the value, or throws a clear error if it is missing or empty. */
    public static String getString(String key) {
        String value = getOptionalString(key);
        if (value.isEmpty()) {
            throw new IllegalStateException("Missing configuration value: " + key);
        }
        return value;
    }

    public static int getInt(String key) {
        String value = getString(key);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(key + " must be a whole number but was '" + value + "'");
        }
    }

    public static BigDecimal getDecimal(String key) {
        String value = getString(key);
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(key + " must be a number but was '" + value + "'");
        }
    }

    public static LocalTime getTime(String key) {
        String value = getString(key);
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            throw new IllegalStateException(key + " must be a time in HH:mm format but was '" + value + "'");
        }
    }

    /** Builds the rules for a product from keys such as personal.min.amount. */
    public static ProductRules getProductRules(LoanProduct product) {
        String prefix = product.name().toLowerCase() + ".";
        return new ProductRules(
                product,
                getDecimal(prefix + "min.amount"),
                getDecimal(prefix + "max.amount"),
                getInt(prefix + "min.tenure"),
                getInt(prefix + "max.tenure"),
                getDecimal(prefix + "min.income"),
                getDecimal(prefix + "interest.rate"));
    }

    /** Branches configured as "BR001:New Delhi Main,BR002:Mumbai Andheri". Keeps file order. */
    public static Map<String, String> getBranches() {
        Map<String, String> branches = new LinkedHashMap<>();
        for (String entry : getString("branches").split(",")) {
            String[] parts = entry.split(":", 2);
            if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                throw new IllegalStateException("Invalid branch entry '" + entry + "'. Expected CODE:Name");
            }
            branches.put(parts[0].trim(), parts[1].trim());
        }
        return branches;
    }

    /**
     * Checks every setting once at startup so that a typo is reported immediately
     * with a clear message instead of failing later in the middle of a workflow.
     */
    public static List<String> validate() {
        List<String> errors = new ArrayList<>();
        // Each check runs on its own, so ALL problems are reported at once, not just the first.
        check(errors, () -> getString("db.url"));
        check(errors, () -> getString("db.username"));
        check(errors, AppConfig::validateBusinessDate);
        for (LoanProduct product : LoanProduct.values()) {
            check(errors, () -> validateProductRules(getProductRules(product), errors));
        }
        check(errors, () -> validateCommonRules(errors));
        check(errors, AppConfig::getBranches);
        check(errors, () -> getTime("utility.review.time"));
        check(errors, () -> getString("output.reports.directory"));
        check(errors, () -> getString("output.forms.directory"));
        return errors;
    }

    /** Runs one configuration check and records its error message instead of stopping. */
    private static void check(List<String> errors, Runnable configCheck) {
        try {
            configCheck.run();
        } catch (IllegalStateException e) {
            errors.add(e.getMessage());
        }
    }

    private static void validateBusinessDate() {
        String value = getOptionalString("business.date");
        if (!value.isEmpty()) {
            try {
                LocalDate.parse(value);
            } catch (DateTimeParseException e) {
                throw new IllegalStateException("business.date must be yyyy-MM-dd or empty but was '" + value + "'");
            }
        }
    }

    private static void validateProductRules(ProductRules rules, List<String> errors) {
        String name = rules.getProduct().name();
        if (rules.getMinAmount().signum() <= 0 || rules.getMinAmount().compareTo(rules.getMaxAmount()) > 0) {
            errors.add(name + ": min.amount must be positive and not greater than max.amount");
        }
        if (rules.getMinTenureMonths() <= 0 || rules.getMinTenureMonths() > rules.getMaxTenureMonths()) {
            errors.add(name + ": min.tenure must be positive and not greater than max.tenure");
        }
        if (rules.getMinMonthlyIncome().signum() <= 0) {
            errors.add(name + ": min.income must be positive");
        }
        if (rules.getAnnualInterestRate().signum() < 0) {
            errors.add(name + ": interest.rate cannot be negative");
        }
    }

    private static void validateCommonRules(List<String> errors) {
        int minAge = getInt("customer.min.age");
        int maxAge = getInt("customer.max.age");
        if (minAge <= 0 || minAge > maxAge) {
            errors.add("customer.min.age must be positive and not greater than customer.max.age");
        }
        BigDecimal maxFoir = getDecimal("eligibility.max.foir");
        if (maxFoir.signum() <= 0 || maxFoir.compareTo(new BigDecimal("100")) > 0) {
            errors.add("eligibility.max.foir must be greater than 0 and at most 100");
        }
        if (getInt("utility.review.overdue.days") < 0) {
            errors.add("utility.review.overdue.days cannot be negative");
        }
        if (getInt("utility.core.push.interval.seconds") <= 0) {
            errors.add("utility.core.push.interval.seconds must be positive");
        }
    }
}
