package com.lending.util;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * EMI and FOIR calculations using BigDecimal.
 *
 * Why BigDecimal and not double? double cannot store most decimal values exactly
 * (0.1 + 0.2 = 0.30000000000000004), which is unacceptable for money.
 */
public final class FinancialCalculator {

    /** Money is stored and displayed with 2 decimal places (paise). */
    public static final int MONEY_SCALE = 2;
    /** FOIR is stored with 4 decimal places and displayed with 2. */
    public static final int FOIR_STORAGE_SCALE = 4;

    /** 20 significant digits for intermediate steps, far more than the 2 we finally keep. */
    private static final MathContext PRECISION = new MathContext(20, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MONTHS_PER_YEAR = new BigDecimal("12");

    private FinancialCalculator() {
    }

    /**
     * EMI = P x r x (1 + r)^n / ((1 + r)^n - 1)
     *   P = principal (requested amount)
     *   r = annual rate / 12 / 100  (monthly rate as a fraction)
     *   n = tenure in months
     * The result is rounded to 2 decimals with HALF_UP.
     */
    public static BigDecimal calculateEmi(BigDecimal principal, BigDecimal annualRatePercent, int tenureMonths) {
        if (principal == null || principal.signum() <= 0) {
            throw new IllegalArgumentException("Principal must be positive");
        }
        if (tenureMonths <= 0) {
            throw new IllegalArgumentException("Tenure must be positive");
        }
        if (annualRatePercent == null || annualRatePercent.signum() < 0) {
            throw new IllegalArgumentException("Interest rate cannot be negative");
        }

        // With 0% interest the formula divides by zero, so EMI is simply P / n.
        if (annualRatePercent.signum() == 0) {
            return principal.divide(BigDecimal.valueOf(tenureMonths), MONEY_SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal monthlyRate = annualRatePercent.divide(MONTHS_PER_YEAR, PRECISION).divide(HUNDRED, PRECISION);
        BigDecimal growthFactor = BigDecimal.ONE.add(monthlyRate).pow(tenureMonths, PRECISION); // (1 + r)^n

        BigDecimal numerator = principal.multiply(monthlyRate, PRECISION).multiply(growthFactor, PRECISION);
        BigDecimal denominator = growthFactor.subtract(BigDecimal.ONE, PRECISION);

        return numerator.divide(denominator, PRECISION).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * FOIR % = (existing obligations + rounded EMI) / monthly income x 100
     * Returned with 4 decimals for storage and display only.
     * The eligibility decision uses isFoirWithinLimit, which does not round at all.
     */
    public static BigDecimal calculateFoirPercentage(BigDecimal obligations, BigDecimal emi, BigDecimal monthlyIncome) {
        if (monthlyIncome == null || monthlyIncome.signum() <= 0) {
            throw new IllegalArgumentException("Monthly income must be positive");
        }
        return obligations.add(emi)
                .multiply(HUNDRED)
                .divide(monthlyIncome, FOIR_STORAGE_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Checks FOIR <= maxFoir without any division or rounding:
     *   (obligations + emi) / income x 100 <= maxFoir
     *   is the same as
     *   (obligations + emi) x 100 <= maxFoir x income      (income is positive)
     * So an applicant at 50.00001% can never be rounded down to 50% and approved.
     */
    public static boolean isFoirWithinLimit(BigDecimal obligations, BigDecimal emi,
                                            BigDecimal monthlyIncome, BigDecimal maxFoirPercent) {
        if (monthlyIncome == null || monthlyIncome.signum() <= 0) {
            throw new IllegalArgumentException("Monthly income must be positive");
        }
        BigDecimal totalObligationsTimesHundred = obligations.add(emi).multiply(HUNDRED);
        BigDecimal allowedLimit = maxFoirPercent.multiply(monthlyIncome);
        return totalObligationsTimesHundred.compareTo(allowedLimit) <= 0;
    }
}
