package com.lending.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A loan application and its stored eligibility assessment.
 *
 * Wrapper types (BigDecimal, Integer, Boolean) are used for values that can be
 * empty (null) while the application is still a DRAFT or not yet decided.
 */
public class LoanApplication {

    private long applicationId;
    private String applicationNumber;
    private long customerId;
    private LoanProduct product;
    private String branchCode;
    private String branchName;

    // Inputs captured in DRAFT
    private BigDecimal requestedAmount;
    private Integer tenureMonths;
    private BigDecimal monthlyIncome;
    private BigDecimal existingMonthlyObligations;

    // Assessment stored at submission
    private BigDecimal annualInterestRate;
    private BigDecimal proposedEmi;
    private BigDecimal foirPercentage;
    private Boolean eligible;
    private String eligibilityReasons;

    private ApplicationStatus status;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime submittedAt;

    // Reviewer decision
    private LocalDateTime decidedAt;
    private String reviewerCode;
    private String decisionReason;

    // Credit approval
    private BigDecimal approvedAmount;
    private LocalDateTime creditDecidedAt;
    private String creditDecidedBy;
    private String creditDecisionReason;
    private String applicationFormPath;

    public long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(long applicationId) {
        this.applicationId = applicationId;
    }

    public String getApplicationNumber() {
        return applicationNumber;
    }

    public void setApplicationNumber(String applicationNumber) {
        this.applicationNumber = applicationNumber;
    }

    public long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(long customerId) {
        this.customerId = customerId;
    }

    public LoanProduct getProduct() {
        return product;
    }

    public void setProduct(LoanProduct product) {
        this.product = product;
    }

    public String getBranchCode() {
        return branchCode;
    }

    public void setBranchCode(String branchCode) {
        this.branchCode = branchCode;
    }

    public String getBranchName() {
        return branchName;
    }

    public void setBranchName(String branchName) {
        this.branchName = branchName;
    }

    public BigDecimal getRequestedAmount() {
        return requestedAmount;
    }

    public void setRequestedAmount(BigDecimal requestedAmount) {
        this.requestedAmount = requestedAmount;
    }

    public Integer getTenureMonths() {
        return tenureMonths;
    }

    public void setTenureMonths(Integer tenureMonths) {
        this.tenureMonths = tenureMonths;
    }

    public BigDecimal getMonthlyIncome() {
        return monthlyIncome;
    }

    public void setMonthlyIncome(BigDecimal monthlyIncome) {
        this.monthlyIncome = monthlyIncome;
    }

    public BigDecimal getExistingMonthlyObligations() {
        return existingMonthlyObligations;
    }

    public void setExistingMonthlyObligations(BigDecimal existingMonthlyObligations) {
        this.existingMonthlyObligations = existingMonthlyObligations;
    }

    public BigDecimal getAnnualInterestRate() {
        return annualInterestRate;
    }

    public void setAnnualInterestRate(BigDecimal annualInterestRate) {
        this.annualInterestRate = annualInterestRate;
    }

    public BigDecimal getProposedEmi() {
        return proposedEmi;
    }

    public void setProposedEmi(BigDecimal proposedEmi) {
        this.proposedEmi = proposedEmi;
    }

    public BigDecimal getFoirPercentage() {
        return foirPercentage;
    }

    public void setFoirPercentage(BigDecimal foirPercentage) {
        this.foirPercentage = foirPercentage;
    }

    public Boolean getEligible() {
        return eligible;
    }

    public void setEligible(Boolean eligible) {
        this.eligible = eligible;
    }

    public String getEligibilityReasons() {
        return eligibilityReasons;
    }

    public void setEligibilityReasons(String eligibilityReasons) {
        this.eligibilityReasons = eligibilityReasons;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public LocalDateTime getDecidedAt() {
        return decidedAt;
    }

    public void setDecidedAt(LocalDateTime decidedAt) {
        this.decidedAt = decidedAt;
    }

    public String getReviewerCode() {
        return reviewerCode;
    }

    public void setReviewerCode(String reviewerCode) {
        this.reviewerCode = reviewerCode;
    }

    public String getDecisionReason() {
        return decisionReason;
    }

    public void setDecisionReason(String decisionReason) {
        this.decisionReason = decisionReason;
    }

    public BigDecimal getApprovedAmount() {
        return approvedAmount;
    }

    public void setApprovedAmount(BigDecimal approvedAmount) {
        this.approvedAmount = approvedAmount;
    }

    public LocalDateTime getCreditDecidedAt() {
        return creditDecidedAt;
    }

    public void setCreditDecidedAt(LocalDateTime creditDecidedAt) {
        this.creditDecidedAt = creditDecidedAt;
    }

    public String getCreditDecidedBy() {
        return creditDecidedBy;
    }

    public void setCreditDecidedBy(String creditDecidedBy) {
        this.creditDecidedBy = creditDecidedBy;
    }

    public String getCreditDecisionReason() {
        return creditDecisionReason;
    }

    public void setCreditDecisionReason(String creditDecisionReason) {
        this.creditDecisionReason = creditDecisionReason;
    }

    public String getApplicationFormPath() {
        return applicationFormPath;
    }

    public void setApplicationFormPath(String applicationFormPath) {
        this.applicationFormPath = applicationFormPath;
    }
}
