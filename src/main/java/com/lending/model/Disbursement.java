package com.lending.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** A simulated loan disbursement. Each application can have at most one. */
public class Disbursement {

    private long disbursementId;
    private long applicationId;
    private String reference;
    private BigDecimal amount;
    private LocalDateTime disbursedAt;
    private String disbursedBy;

    public long getDisbursementId() {
        return disbursementId;
    }

    public void setDisbursementId(long disbursementId) {
        this.disbursementId = disbursementId;
    }

    public long getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(long applicationId) {
        this.applicationId = applicationId;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public LocalDateTime getDisbursedAt() {
        return disbursedAt;
    }

    public void setDisbursedAt(LocalDateTime disbursedAt) {
        this.disbursedAt = disbursedAt;
    }

    public String getDisbursedBy() {
        return disbursedBy;
    }

    public void setDisbursedBy(String disbursedBy) {
        this.disbursedBy = disbursedBy;
    }
}
