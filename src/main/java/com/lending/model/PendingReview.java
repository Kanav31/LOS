package com.lending.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One UNDER_REVIEW application as seen by the overdue review utility
 * (application details joined with the customer name).
 */
public class PendingReview {

    private final long applicationId;
    private final String applicationNumber;
    private final String customerName;
    private final LoanProduct product;
    private final String branchCode;
    private final BigDecimal requestedAmount;
    private final LocalDate submittedDate;

    public PendingReview(long applicationId, String applicationNumber, String customerName,
                         LoanProduct product, String branchCode, BigDecimal requestedAmount,
                         LocalDate submittedDate) {
        this.applicationId = applicationId;
        this.applicationNumber = applicationNumber;
        this.customerName = customerName;
        this.product = product;
        this.branchCode = branchCode;
        this.requestedAmount = requestedAmount;
        this.submittedDate = submittedDate;
    }

    public long getApplicationId() {
        return applicationId;
    }

    public String getApplicationNumber() {
        return applicationNumber;
    }

    public String getCustomerName() {
        return customerName;
    }

    public LoanProduct getProduct() {
        return product;
    }

    public String getBranchCode() {
        return branchCode;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }

    public LocalDate getSubmittedDate() {
        return submittedDate;
    }
}
