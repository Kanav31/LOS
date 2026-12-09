package com.lending.model;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Outcome of the automatic eligibility assessment done at submission.
 * EMI and FOIR are null when the inputs did not allow them to be calculated.
 */
public class EligibilityResult {

    /** Separator used when the reasons are stored in one database column. */
    public static final String REASON_SEPARATOR = " | ";

    private final BigDecimal annualInterestRate;
    private final BigDecimal emi;
    private final BigDecimal foirPercentage;
    private final List<String> failedReasons;

    public EligibilityResult(BigDecimal annualInterestRate, BigDecimal emi,
                             BigDecimal foirPercentage, List<String> failedReasons) {
        this.annualInterestRate = annualInterestRate;
        this.emi = emi;
        this.foirPercentage = foirPercentage;
        this.failedReasons = new ArrayList<>(failedReasons);
    }

    /** Eligible only when no rule failed. */
    public boolean isEligible() {
        return failedReasons.isEmpty();
    }

    public BigDecimal getAnnualInterestRate() {
        return annualInterestRate;
    }

    public BigDecimal getEmi() {
        return emi;
    }

    public BigDecimal getFoirPercentage() {
        return foirPercentage;
    }

    public List<String> getFailedReasons() {
        return new ArrayList<>(failedReasons);
    }

    /** All failed reasons joined into one string for storage, or null when eligible. */
    public String getReasonsAsText() {
        if (failedReasons.isEmpty()) {
            return null;
        }
        return String.join(REASON_SEPARATOR, failedReasons);
    }
}
