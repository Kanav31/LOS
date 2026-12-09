package com.lending.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CurrencyFormatterTest {

    @Test
    void shouldUseIndianDigitGrouping() {
        assertEquals("50,000.00", CurrencyFormatter.formatIndian(new BigDecimal("50000")));
        assertEquals("1,00,000.00", CurrencyFormatter.formatIndian(new BigDecimal("100000")));
        assertEquals("10,00,000.00", CurrencyFormatter.formatIndian(new BigDecimal("1000000")));
        assertEquals("1,23,45,678.50", CurrencyFormatter.formatIndian(new BigDecimal("12345678.5")));
        assertEquals("12,34,56,78,901.00", CurrencyFormatter.formatIndian(new BigDecimal("12345678901")));
    }

    @Test
    void shouldNotAddCommasToSmallAmounts() {
        assertEquals("0.00", CurrencyFormatter.formatIndian(BigDecimal.ZERO));
        assertEquals("999.00", CurrencyFormatter.formatIndian(new BigDecimal("999")));
        assertEquals("1,000.00", CurrencyFormatter.formatIndian(new BigDecimal("1000")));
        assertEquals("8,884.88", CurrencyFormatter.formatIndian(new BigDecimal("8884.88")));
    }

    @Test
    void shouldRoundHalfUpToTwoDecimals() {
        assertEquals("1.01", CurrencyFormatter.formatIndian(new BigDecimal("1.005")));
        assertEquals("1,00,000.00", CurrencyFormatter.formatIndian(new BigDecimal("99999.999")));
    }

    @Test
    void shouldFormatNegativeAndNullValues() {
        assertEquals("-1,00,000.00", CurrencyFormatter.formatIndian(new BigDecimal("-100000")));
        assertEquals("-", CurrencyFormatter.formatIndian(null));
    }

    @Test
    void shouldFormatInrAndPercent() {
        assertEquals("INR 1,00,000.00", CurrencyFormatter.formatInr(new BigDecimal("100000")));
        assertEquals("46.28%", CurrencyFormatter.formatPercent(new BigDecimal("46.2829")));
    }
}
