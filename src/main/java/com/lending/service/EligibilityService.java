package com.lending.service;

import com.lending.model.Customer;
import com.lending.model.EligibilityResult;
import com.lending.model.LoanApplication;
import com.lending.model.ProductRules;
import com.lending.util.AppConfig;
import com.lending.util.BusinessDateUtil;
import com.lending.util.CurrencyFormatter;
import com.lending.util.FinancialCalculator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The automatic eligibility assessment done when an application is submitted.
 *
 * Every rule is checked, even after one has failed, so the applicant sees ALL
 * reasons at once. This class does not touch the database, which makes it easy
 * to unit-test every boundary.
 */
public class EligibilityService {

    public EligibilityResult assess(Customer customer, LoanApplication application, LocalDate businessDate) {
        ProductRules rules = AppConfig.getProductRules(application.getProduct());
        List<String> reasons = new ArrayList<>();

        checkRequiredFields(application, reasons);
        checkAge(customer, businessDate, reasons);
        checkAmountAndTenure(application, rules, reasons);
        checkIncomeAndObligations(application, rules, reasons);

        // EMI can only be calculated with a positive amount and tenure.
        BigDecimal emi = null;
        if (isPositive(application.getRequestedAmount()) && isPositive(application.getTenureMonths())) {
            emi = FinancialCalculator.calculateEmi(application.getRequestedAmount(),
                    rules.getAnnualInterestRate(), application.getTenureMonths());
        }

        // FOIR additionally needs positive income and non-negative obligations.
        BigDecimal foir = null;
        BigDecimal income = application.getMonthlyIncome();
        BigDecimal obligations = application.getExistingMonthlyObligations();
        if (emi != null && isPositive(income) && obligations != null && obligations.signum() >= 0) {
            foir = FinancialCalculator.calculateFoirPercentage(obligations, emi, income);
            BigDecimal maxFoir = AppConfig.getDecimal("eligibility.max.foir");
            if (!FinancialCalculator.isFoirWithinLimit(obligations, emi, income, maxFoir)) {
                reasons.add("FOIR " + CurrencyFormatter.formatPercent(foir) + " exceeds the maximum allowed "
                        + maxFoir.stripTrailingZeros().toPlainString() + "%.");
            }
        }
        return new EligibilityResult(rules.getAnnualInterestRate(), emi, foir, reasons);
    }

    private void checkRequiredFields(LoanApplication application, List<String> reasons) {
        if (application.getProduct() == null) {
            reasons.add("Loan product is missing or invalid.");
        }
        if (application.getRequestedAmount() == null) {
            reasons.add("Requested amount is required.");
        }
        if (application.getTenureMonths() == null) {
            reasons.add("Tenure in months is required.");
        }
        if (application.getMonthlyIncome() == null) {
            reasons.add("Monthly net income is required.");
        }
        if (application.getExistingMonthlyObligations() == null) {
            reasons.add("Existing monthly obligations are required (enter 0 if none).");
        }
    }

    private void checkAge(Customer customer, LocalDate businessDate, List<String> reasons) {
        int minAge = AppConfig.getInt("customer.min.age");
        int maxAge = AppConfig.getInt("customer.max.age");
        int age = BusinessDateUtil.calculateAge(customer.getDateOfBirth(), businessDate);
        if (age < minAge) {
            reasons.add("Customer age " + age + " is below the minimum age of " + minAge + " years.");
        } else if (age > maxAge) {
            reasons.add("Customer age " + age + " is above the maximum age of " + maxAge + " years.");
        }
    }

    private void checkAmountAndTenure(LoanApplication application, ProductRules rules, List<String> reasons) {
        String product = rules.getProduct().name();
        BigDecimal amount = application.getRequestedAmount();
        if (amount != null) {
            if (amount.signum() <= 0) {
                reasons.add("Requested amount must be positive.");
            } else if (amount.compareTo(rules.getMinAmount()) < 0) {
                reasons.add("Requested amount " + CurrencyFormatter.formatInr(amount) + " is below the "
                        + product + " minimum of " + CurrencyFormatter.formatInr(rules.getMinAmount()) + ".");
            } else if (amount.compareTo(rules.getMaxAmount()) > 0) {
                reasons.add("Requested amount " + CurrencyFormatter.formatInr(amount) + " is above the "
                        + product + " maximum of " + CurrencyFormatter.formatInr(rules.getMaxAmount()) + ".");
            }
        }
        Integer tenure = application.getTenureMonths();
        if (tenure != null) {
            if (tenure <= 0) {
                reasons.add("Tenure must be a positive whole number of months.");
            } else if (tenure < rules.getMinTenureMonths() || tenure > rules.getMaxTenureMonths()) {
                reasons.add("Tenure of " + tenure + " months is outside the " + product + " range of "
                        + rules.getMinTenureMonths() + " to " + rules.getMaxTenureMonths() + " months.");
            }
        }
    }

    private void checkIncomeAndObligations(LoanApplication application, ProductRules rules, List<String> reasons) {
        BigDecimal income = application.getMonthlyIncome();
        if (income != null) {
            if (income.signum() <= 0) {
                reasons.add("Monthly net income must be positive.");
            } else if (income.compareTo(rules.getMinMonthlyIncome()) < 0) {
                reasons.add("Monthly net income " + CurrencyFormatter.formatInr(income) + " is below the "
                        + rules.getProduct().name() + " minimum of "
                        + CurrencyFormatter.formatInr(rules.getMinMonthlyIncome()) + ".");
            }
        }
        BigDecimal obligations = application.getExistingMonthlyObligations();
        if (obligations != null && obligations.signum() < 0) {
            reasons.add("Existing monthly obligations cannot be negative.");
        }
    }

    private static boolean isPositive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    private static boolean isPositive(Integer value) {
        return value != null && value > 0;
    }
}
