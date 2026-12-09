package com.lending.model;

import java.math.BigDecimal;

/**
 * Business limits for one loan product. Values come from application.properties,
 * so the business can change them without changing code. All limits are inclusive.
 */
public class ProductRules {

    private final LoanProduct product;
    private final BigDecimal minAmount;
    private final BigDecimal maxAmount;
    private final int minTenureMonths;
    private final int maxTenureMonths;
    private final BigDecimal minMonthlyIncome;
    private final BigDecimal annualInterestRate;

    public ProductRules(LoanProduct product, BigDecimal minAmount, BigDecimal maxAmount,
                        int minTenureMonths, int maxTenureMonths,
                        BigDecimal minMonthlyIncome, BigDecimal annualInterestRate) {
        this.product = product;
        this.minAmount = minAmount;
        this.maxAmount = maxAmount;
        this.minTenureMonths = minTenureMonths;
        this.maxTenureMonths = maxTenureMonths;
        this.minMonthlyIncome = minMonthlyIncome;
        this.annualInterestRate = annualInterestRate;
    }

    public LoanProduct getProduct() {
        return product;
    }

    public BigDecimal getMinAmount() {
        return minAmount;
    }

    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public int getMinTenureMonths() {
        return minTenureMonths;
    }

    public int getMaxTenureMonths() {
        return maxTenureMonths;
    }

    public BigDecimal getMinMonthlyIncome() {
        return minMonthlyIncome;
    }

    public BigDecimal getAnnualInterestRate() {
        return annualInterestRate;
    }
}
