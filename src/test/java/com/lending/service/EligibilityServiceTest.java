package com.lending.service;

import com.lending.model.Customer;
import com.lending.model.EligibilityResult;
import com.lending.model.LoanApplication;
import com.lending.model.LoanProduct;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boundary tests for every eligibility rule. In each test only ONE input is at
 * the boundary; all other inputs are comfortably valid, so the result shows the
 * effect of that single rule.
 */
class EligibilityServiceTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 10, 26);
    private static final LocalDate DOB_AGE_30 = LocalDate.of(1996, 1, 1);

    private final EligibilityService service = new EligibilityService();

    // ---------- helpers ----------

    private static Customer customerBornOn(LocalDate dateOfBirth) {
        return new Customer("Test Customer", dateOfBirth, "9000000000", "Test Address", "PAN: TEST");
    }

    /** A PERSONAL application that passes every rule (EMI 1112.22, FOIR about 1.1%). */
    private static LoanApplication validPersonal() {
        LoanApplication application = new LoanApplication();
        application.setProduct(LoanProduct.PERSONAL);
        application.setRequestedAmount(new BigDecimal("50000"));
        application.setTenureMonths(60);
        application.setMonthlyIncome(new BigDecimal("100000"));
        application.setExistingMonthlyObligations(BigDecimal.ZERO);
        return application;
    }

    private static LoanApplication validEducation() {
        LoanApplication application = validPersonal();
        application.setProduct(LoanProduct.EDUCATION);
        application.setRequestedAmount(new BigDecimal("100000"));
        application.setTenureMonths(84);
        return application;
    }

    private EligibilityResult assess(LoanApplication application) {
        return service.assess(customerBornOn(DOB_AGE_30), application, BUSINESS_DATE);
    }

    private void assertEligible(LoanApplication application) {
        EligibilityResult result = assess(application);
        assertTrue(result.isEligible(), "Expected eligible but got: " + result.getFailedReasons());
    }

    private void assertSingleFailure(LoanApplication application, String expectedText) {
        EligibilityResult result = assess(application);
        assertFalse(result.isEligible());
        assertEquals(1, result.getFailedReasons().size(), "Reasons: " + result.getFailedReasons());
        assertTrue(result.getFailedReasons().get(0).contains(expectedText), result.getFailedReasons().get(0));
    }

    // ---------- age: 20, 21, 60, 61 ----------

    @Test
    void shouldRejectAge20() {
        EligibilityResult result = service.assess(customerBornOn(LocalDate.of(2005, 10, 27)), validPersonal(), BUSINESS_DATE);
        assertEquals(1, result.getFailedReasons().size());
        assertTrue(result.getFailedReasons().get(0).contains("age 20 is below"));
    }

    @Test
    void shouldAcceptAge21OnBirthday() {
        assertTrue(service.assess(customerBornOn(LocalDate.of(2005, 10, 26)), validPersonal(), BUSINESS_DATE).isEligible());
    }

    @Test
    void shouldAcceptAge60UntilTheDayBefore61stBirthday() {
        assertTrue(service.assess(customerBornOn(LocalDate.of(1965, 10, 27)), validPersonal(), BUSINESS_DATE).isEligible());
    }

    @Test
    void shouldRejectAge61() {
        EligibilityResult result = service.assess(customerBornOn(LocalDate.of(1965, 10, 26)), validPersonal(), BUSINESS_DATE);
        assertEquals(1, result.getFailedReasons().size());
        assertTrue(result.getFailedReasons().get(0).contains("age 61 is above"));
    }

    // ---------- PERSONAL amount and tenure ----------

    @Test
    void shouldAcceptPersonalAmountBoundaries() {
        LoanApplication minimum = validPersonal();
        minimum.setRequestedAmount(new BigDecimal("50000"));
        assertEligible(minimum);
        LoanApplication maximum = validPersonal();
        maximum.setRequestedAmount(new BigDecimal("500000"));
        assertEligible(maximum);
    }

    @Test
    void shouldRejectPersonalAmountOutsideBoundaries() {
        LoanApplication below = validPersonal();
        below.setRequestedAmount(new BigDecimal("49999.99"));
        assertSingleFailure(below, "below the PERSONAL minimum");
        LoanApplication above = validPersonal();
        above.setRequestedAmount(new BigDecimal("500000.01"));
        assertSingleFailure(above, "above the PERSONAL maximum");
    }

    @Test
    void shouldApplyPersonalTenureBoundaries() {
        LoanApplication application = validPersonal();
        application.setTenureMonths(12);
        assertEligible(application);
        application.setTenureMonths(60);
        assertEligible(application);
        application.setTenureMonths(11);
        assertSingleFailure(application, "outside the PERSONAL range");
        application.setTenureMonths(61);
        assertSingleFailure(application, "outside the PERSONAL range");
    }

    // ---------- EDUCATION amount and tenure ----------

    @Test
    void shouldApplyEducationAmountBoundaries() {
        LoanApplication application = validEducation();
        application.setRequestedAmount(new BigDecimal("100000"));
        assertEligible(application);
        application.setRequestedAmount(new BigDecimal("1000000"));
        assertEligible(application);
        application.setRequestedAmount(new BigDecimal("99999.99"));
        assertSingleFailure(application, "below the EDUCATION minimum");
        application.setRequestedAmount(new BigDecimal("1000000.01"));
        assertSingleFailure(application, "above the EDUCATION maximum");
    }

    @Test
    void shouldApplyEducationTenureBoundaries() {
        LoanApplication application = validEducation();
        application.setTenureMonths(12);
        assertEligible(application);
        application.setTenureMonths(84);
        assertEligible(application);
        application.setTenureMonths(11);
        assertSingleFailure(application, "outside the EDUCATION range");
        application.setTenureMonths(85);
        assertSingleFailure(application, "outside the EDUCATION range");
    }

    // ---------- income and obligations ----------

    @Test
    void shouldApplyPersonalMinimumIncome() {
        LoanApplication application = validPersonal();
        application.setMonthlyIncome(new BigDecimal("20000"));
        assertEligible(application);
        application.setMonthlyIncome(new BigDecimal("19999.99"));
        assertSingleFailure(application, "below the PERSONAL minimum");
    }

    @Test
    void shouldApplyEducationMinimumIncome() {
        LoanApplication application = validEducation();
        application.setMonthlyIncome(new BigDecimal("15000"));
        assertEligible(application);
        application.setMonthlyIncome(new BigDecimal("14999.99"));
        assertSingleFailure(application, "below the EDUCATION minimum");
    }

    @Test
    void shouldRejectNegativeIncomeWithoutCalculatingFoir() {
        LoanApplication application = validPersonal();
        application.setMonthlyIncome(new BigDecimal("-1"));
        EligibilityResult result = assess(application);
        assertSingleFailure(application, "income must be positive");
        assertNull(result.getFoirPercentage());
    }

    @Test
    void shouldRejectNegativeObligations() {
        LoanApplication application = validPersonal();
        application.setExistingMonthlyObligations(new BigDecimal("-0.01"));
        assertSingleFailure(application, "cannot be negative");
    }

    @Test
    void shouldRejectZeroOrNegativeTenure() {
        LoanApplication application = validPersonal();
        application.setTenureMonths(0);
        assertSingleFailure(application, "positive whole number");
        assertNull(assess(application).getEmi());
    }

    @Test
    void shouldRejectZeroAmount() {
        LoanApplication application = validPersonal();
        application.setRequestedAmount(BigDecimal.ZERO);
        assertSingleFailure(application, "must be positive");
    }

    // ---------- worked example and FOIR boundary ----------

    @Test
    void shouldMatchWorkedExampleEligibleCase() {
        LoanApplication application = validPersonal();
        application.setRequestedAmount(new BigDecimal("100000"));
        application.setTenureMonths(12);
        application.setMonthlyIncome(new BigDecimal("30000"));
        application.setExistingMonthlyObligations(new BigDecimal("5000"));
        EligibilityResult result = assess(application);
        assertTrue(result.isEligible());
        assertEquals(new BigDecimal("8884.88"), result.getEmi());
        assertEquals(new BigDecimal("12"), result.getAnnualInterestRate());
        assertEquals(new BigDecimal("46.2829"), result.getFoirPercentage());
    }

    @Test
    void shouldMatchWorkedExampleIneligibleCase() {
        LoanApplication application = validPersonal();
        application.setRequestedAmount(new BigDecimal("100000"));
        application.setTenureMonths(12);
        application.setMonthlyIncome(new BigDecimal("30000"));
        application.setExistingMonthlyObligations(new BigDecimal("7000"));
        assertSingleFailure(application, "FOIR 52.95% exceeds");
    }

    @Test
    void shouldAcceptFoirOfExactly50AndRejectOnePaisaMore() {
        LoanApplication application = validPersonal();
        application.setRequestedAmount(new BigDecimal("100000"));
        application.setTenureMonths(12);
        application.setMonthlyIncome(new BigDecimal("30000"));
        application.setExistingMonthlyObligations(new BigDecimal("6115.12"));
        assertEligible(application);
        application.setExistingMonthlyObligations(new BigDecimal("6115.13"));
        assertSingleFailure(application, "exceeds the maximum allowed 50%");
    }

    // ---------- all reasons collected ----------

    @Test
    void shouldReportEveryFailedRuleTogether() {
        LoanApplication application = validPersonal();
        application.setRequestedAmount(new BigDecimal("100000"));
        application.setTenureMonths(12);
        application.setMonthlyIncome(new BigDecimal("15000"));         // below 20000 minimum
        application.setExistingMonthlyObligations(new BigDecimal("5000")); // FOIR (5000+8884.88)/15000 = 92.57%
        EligibilityResult result = service.assess(customerBornOn(LocalDate.of(2006, 1, 1)), application, BUSINESS_DATE);
        assertFalse(result.isEligible());
        assertEquals(3, result.getFailedReasons().size(), "Reasons: " + result.getFailedReasons());
        assertTrue(result.getReasonsAsText().contains("age 20"));
        assertTrue(result.getReasonsAsText().contains("income"));
        assertTrue(result.getReasonsAsText().contains("FOIR"));
    }

    @Test
    void shouldReportEveryMissingRequiredField() {
        LoanApplication application = new LoanApplication();
        application.setProduct(LoanProduct.PERSONAL);
        EligibilityResult result = assess(application);
        assertEquals(4, result.getFailedReasons().size(), "Reasons: " + result.getFailedReasons());
        assertNull(result.getEmi());
    }
}
