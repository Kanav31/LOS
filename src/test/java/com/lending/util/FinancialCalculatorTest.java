package com.lending.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FinancialCalculatorTest {

    private static final BigDecimal MAX_FOIR = new BigDecimal("50");
    private static final BigDecimal WORKED_EXAMPLE_EMI = new BigDecimal("8884.88");

    @Test
    void shouldCalculateEmiOf8884_88ForWorkedExample() {
        BigDecimal emi = FinancialCalculator.calculateEmi(new BigDecimal("100000"), new BigDecimal("12"), 12);
        assertEquals(WORKED_EXAMPLE_EMI, emi);
    }

    @Test
    void shouldGiveFoirOf46_28AndPassWhenObligationsAre5000() {
        BigDecimal foir = FinancialCalculator.calculateFoirPercentage(
                new BigDecimal("5000"), WORKED_EXAMPLE_EMI, new BigDecimal("30000"));
        assertEquals("46.28%", CurrencyFormatter.formatPercent(foir));
        assertTrue(FinancialCalculator.isFoirWithinLimit(
                new BigDecimal("5000"), WORKED_EXAMPLE_EMI, new BigDecimal("30000"), MAX_FOIR));
    }

    @Test
    void shouldGiveFoirOf52_95AndFailWhenObligationsAre7000() {
        BigDecimal foir = FinancialCalculator.calculateFoirPercentage(
                new BigDecimal("7000"), WORKED_EXAMPLE_EMI, new BigDecimal("30000"));
        assertEquals("52.95%", CurrencyFormatter.formatPercent(foir));
        assertFalse(FinancialCalculator.isFoirWithinLimit(
                new BigDecimal("7000"), WORKED_EXAMPLE_EMI, new BigDecimal("30000"), MAX_FOIR));
    }

    @Test
    void shouldPassWhenFoirIsExactly50Percent() {
        // 6115.12 + 8884.88 = 15000.00 = exactly 50% of 30000
        BigDecimal obligations = new BigDecimal("6115.12");
        assertEquals(0, new BigDecimal("50").compareTo(FinancialCalculator.calculateFoirPercentage(
                obligations, WORKED_EXAMPLE_EMI, new BigDecimal("30000"))));
        assertTrue(FinancialCalculator.isFoirWithinLimit(obligations, WORKED_EXAMPLE_EMI,
                new BigDecimal("30000"), MAX_FOIR));
    }

    @Test
    void shouldFailWhenFoirIsOnePaisaAbove50Percent() {
        // 6115.13 + 8884.88 = 15000.01 -> 50.0000333...% ; rounded to 2 decimals it LOOKS like 50.00%
        BigDecimal obligations = new BigDecimal("6115.13");
        assertFalse(FinancialCalculator.isFoirWithinLimit(obligations, WORKED_EXAMPLE_EMI,
                new BigDecimal("30000"), MAX_FOIR));
    }

    @Test
    void shouldDividePrincipalByTenureWhenInterestRateIsZero() {
        BigDecimal emi = FinancialCalculator.calculateEmi(new BigDecimal("120000"), BigDecimal.ZERO, 12);
        assertEquals(new BigDecimal("10000.00"), emi);
    }

    @Test
    void shouldCalculateEducationEmiAtTenPercent() {
        // 100000 over 84 months at 10% p.a.
        BigDecimal emi = FinancialCalculator.calculateEmi(new BigDecimal("100000"), new BigDecimal("10"), 84);
        assertEquals(new BigDecimal("1660.12"), emi);
    }

    @Test
    void shouldRejectInvalidEmiInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> FinancialCalculator.calculateEmi(BigDecimal.ZERO, new BigDecimal("12"), 12));
        assertThrows(IllegalArgumentException.class,
                () -> FinancialCalculator.calculateEmi(new BigDecimal("100000"), new BigDecimal("12"), 0));
        assertThrows(IllegalArgumentException.class,
                () -> FinancialCalculator.calculateEmi(new BigDecimal("100000"), new BigDecimal("-1"), 12));
    }

    @Test
    void shouldRejectZeroIncomeForFoir() {
        assertThrows(IllegalArgumentException.class, () -> FinancialCalculator.calculateFoirPercentage(
                BigDecimal.ZERO, WORKED_EXAMPLE_EMI, BigDecimal.ZERO));
    }
}
